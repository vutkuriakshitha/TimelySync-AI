// src/components/common/ServerStatusBanner.jsx
import React, { useEffect, useState } from "react";
import { Alert, Spinner } from "react-bootstrap";
import axios from "axios";
import { API_BASE_URL } from "../../services/api";

// The backend's health endpoint lives next to /api, not under it.
const HEALTH_URL = `${API_BASE_URL.replace(/\/api\/?$/, "")}/actuator/health`;
const SHOW_AFTER_MS = 2500; // a fast answer means the server is awake: show nothing
const RETRY_MS = 5000;

/**
 * Free hosting puts the servers to sleep after ~15 minutes idle, and waking takes
 * 1 to 3 minutes. This pings the backend health check and, if it is slow, tells
 * the user to wait instead of letting their first login fail with a timeout.
 */
const ServerStatusBanner = () => {
  const [status, setStatus] = useState("checking"); // checking | waking | ready
  const [slow, setSlow] = useState(false);

  useEffect(() => {
    let cancelled = false;
    let retryTimer;
    const slowTimer = setTimeout(() => !cancelled && setSlow(true), SHOW_AFTER_MS);

    const ping = async () => {
      try {
        await axios.get(HEALTH_URL, { timeout: 60000 });
        if (!cancelled) setStatus("ready");
      } catch (error) {
        if (cancelled) return;
        setStatus("waking");
        retryTimer = setTimeout(ping, RETRY_MS);
      }
    };
    ping();

    return () => {
      cancelled = true;
      clearTimeout(slowTimer);
      clearTimeout(retryTimer);
    };
  }, []);

  if (!slow) return null;
  if (status === "ready") {
    return (
      <Alert variant="success" className="small py-2" role="status">
        Servers are ready. You can sign in now.
      </Alert>
    );
  }
  return (
    <Alert variant="warning" className="small py-2 d-flex align-items-center gap-2" role="status">
      <Spinner animation="border" size="sm" />
      <span>Waking up the servers. This can take 1 to 3 minutes on free hosting.</span>
    </Alert>
  );
};

export default ServerStatusBanner;
