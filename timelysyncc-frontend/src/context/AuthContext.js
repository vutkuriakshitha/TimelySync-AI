// src/context/AuthContext.js
import React, { createContext, useState, useEffect, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import toast from "react-hot-toast";
import authService from "../services/authService";
import { registerUnauthorizedHandler } from "../services/api";

export const AuthContext = createContext();

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();

  const clearSession = useCallback(() => {
    localStorage.removeItem("token");
    localStorage.removeItem("user");
    setUser(null);
  }, []);

  // Validate any stored token against the server on first load, rather than
  // trusting stale localStorage data blindly.
  useEffect(() => {
    const bootstrap = async () => {
      const token = localStorage.getItem("token");
      if (!token) {
        setLoading(false);
        return;
      }
      try {
        const response = await authService.getCurrentUser();
        setUser(response.data);
        localStorage.setItem("user", JSON.stringify(response.data));
      } catch (error) {
        clearSession();
      } finally {
        setLoading(false);
      }
    };
    bootstrap();
  }, [clearSession]);

  // Register a global 401 handler so expired tokens on protected pages
  // force a clean logout — but never yank users off public auth routes.
  useEffect(() => {
    registerUnauthorizedHandler(() => {
      const path = window.location.pathname || "";
      const onPublicAuth =
        path.startsWith("/login") ||
        path.startsWith("/signup") ||
        path.startsWith("/register") ||
        path.startsWith("/forgot-password") ||
        path.startsWith("/reset-password");

      clearSession();
      if (!onPublicAuth) {
        toast.error("Your session has expired. Please log in again.");
        navigate("/login");
      }
    });
  }, [clearSession, navigate]);

  const authErrorMessage = (error, fallback) => {
    const status = error.response?.status;
    if (status === 429) {
      return "Too many attempts. Please wait a minute and try again.";
    }
    return (
      error.response?.data?.message ||
      (error.code === "ECONNABORTED"
        ? "Server took too long to respond. Please try again."
        : error.message?.includes("Network")
          ? "Cannot reach the server. Is the backend running?"
          : fallback)
    );
  };

  const login = async (email, password) => {
    try {
      const response = await authService.login(email.trim().toLowerCase(), password);
      const { token, user: userData } = response.data;

      localStorage.setItem("token", token);
      localStorage.setItem("user", JSON.stringify(userData));
      setUser(userData);

      toast.success(`Welcome back, ${userData.name}!`);
      navigate("/dashboard");

      return { success: true };
    } catch (error) {
      const message = authErrorMessage(error, "Login failed. Please try again.");
      toast.error(message);
      return { success: false, error: message };
    }
  };

  const register = async (name, email, password) => {
    try {
      const response = await authService.register(name, email.trim().toLowerCase(), password);
      const { token, user: userData } = response.data;

      localStorage.setItem("token", token);
      localStorage.setItem("user", JSON.stringify(userData));
      setUser(userData);

      toast.success(`Welcome to TimelySync, ${userData.name}!`);
      navigate("/dashboard");

      return { success: true };
    } catch (error) {
      const message = authErrorMessage(
        error,
        "Registration failed. Please try again.",
      );
      toast.error(message);
      return { success: false, error: message };
    }
  };

  const logout = async () => {
    try {
      await authService.logout();
    } catch (error) {
      // Stateless JWT - logout is best-effort on the server; always clear locally.
    }
    clearSession();
    toast.success("Logged out successfully");
    navigate("/login");
  };

  const updateUser = async (updates) => {
    try {
      const response = await authService.updateProfile(updates);
      setUser(response.data);
      localStorage.setItem("user", JSON.stringify(response.data));
      return { success: true };
    } catch (error) {
      const message =
        error.response?.data?.message || "Failed to update profile";
      toast.error(message);
      return { success: false, error: message };
    }
  };

  const changePassword = async (currentPassword, newPassword) => {
    try {
      const response = await authService.changePassword(currentPassword, newPassword);
      // Changing the password signs out other sessions; keep this one with the new token.
      if (response.data?.token) {
        localStorage.setItem("token", response.data.token);
      }
      toast.success("Password updated. Other devices have been signed out.");
      return { success: true };
    } catch (error) {
      const message =
        error.response?.data?.message || "Failed to change password";
      toast.error(message);
      return { success: false, error: message };
    }
  };

  const deleteAccount = async () => {
    try {
      await authService.deleteAccount();
      clearSession();
      toast.success("Account deleted");
      navigate("/login");
      return { success: true };
    } catch (error) {
      const message =
        error.response?.data?.message || "Failed to delete account";
      toast.error(message);
      return { success: false, error: message };
    }
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        login,
        register,
        logout,
        updateUser,
        changePassword,
        deleteAccount,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};
