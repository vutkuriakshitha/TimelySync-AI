// src/pages/Settings.jsx
import React, { useContext, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Container,
  Row,
  Col,
  Card,
  Form,
  Button,
  Modal,
  Alert,
} from "react-bootstrap";
import { Bell, Shield, Moon, Globe, Save, AlertTriangle } from "lucide-react";
import { AuthContext } from "../context/AuthContext";
import toast from "react-hot-toast";

const Settings = () => {
  const { user, updateUser, changePassword, deleteAccount } = useContext(AuthContext);
  const navigate = useNavigate();

  // Reminder preferences are saved on the server (they drive the reminder job);
  // dark mode is a display preference for this device only.
  const [settings, setSettings] = useState({
    emailNotifications: user?.emailNotifications !== false,
    inAppReminders: user?.inAppReminders !== false,
    reminderLeadMinutes: user?.reminderLeadMinutes || 60,
    darkMode: localStorage.getItem("darkMode") === "true",
  });
  const [saving, setSaving] = useState(false);

  const [showPasswordModal, setShowPasswordModal] = useState(false);
  const [passwordForm, setPasswordForm] = useState({ currentPassword: "", newPassword: "", confirmPassword: "" });
  const [passwordError, setPasswordError] = useState("");
  const [changingPassword, setChangingPassword] = useState(false);

  const [showDeleteModal, setShowDeleteModal] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const handleSave = async () => {
    localStorage.setItem("darkMode", String(settings.darkMode));
    document.body.classList.toggle("dark-mode", settings.darkMode);
    setSaving(true);
    const result = await updateUser({
      emailNotifications: settings.emailNotifications,
      inAppReminders: settings.inAppReminders,
      reminderLeadMinutes: Number(settings.reminderLeadMinutes),
    });
    setSaving(false);
    if (result.success) toast.success("Settings saved");
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    setPasswordError("");

    if (passwordForm.newPassword !== passwordForm.confirmPassword) {
      setPasswordError("New passwords do not match");
      return;
    }
    if (passwordForm.newPassword.length < 8) {
      setPasswordError("New password must be at least 8 characters");
      return;
    }

    setChangingPassword(true);
    const result = await changePassword(passwordForm.currentPassword, passwordForm.newPassword);
    setChangingPassword(false);
    if (result.success) {
      setShowPasswordModal(false);
      setPasswordForm({ currentPassword: "", newPassword: "", confirmPassword: "" });
    } else {
      setPasswordError(result.error);
    }
  };

  const handleDeleteAccount = async () => {
    setDeleting(true);
    const result = await deleteAccount();
    setDeleting(false);
    if (result.success) {
      navigate("/login");
    }
  };

  return (
    <Container fluid className="py-4">
      <Row>
        <Col lg={8} className="mx-auto">
          <h2 className="mb-4">Settings</h2>

          <Card className="shadow-sm mb-4">
            <Card.Body>
              <h5 className="mb-3 d-flex align-items-center gap-2">
                <Bell size={18} /> Notifications
              </h5>
              <p className="text-muted small mb-3">
                You get one reminder per task before its deadline. Email reminders need email to be set up on the server.
              </p>
              <Form>
                <Form.Check
                  type="switch"
                  label="Email reminders"
                  checked={settings.emailNotifications}
                  onChange={(e) => setSettings({ ...settings, emailNotifications: e.target.checked })}
                  className="mb-3"
                />
                <Form.Check
                  type="switch"
                  label="In-app reminders"
                  checked={settings.inAppReminders}
                  onChange={(e) => setSettings({ ...settings, inAppReminders: e.target.checked })}
                  className="mb-3"
                />
                <Form.Group className="mt-3">
                  <Form.Label>Remind me</Form.Label>
                  <Form.Select
                    value={settings.reminderLeadMinutes}
                    onChange={(e) => setSettings({ ...settings, reminderLeadMinutes: e.target.value })}
                  >
                    <option value={15}>15 minutes before</option>
                    <option value={30}>30 minutes before</option>
                    <option value={60}>1 hour before</option>
                    <option value={1440}>1 day before</option>
                  </Form.Select>
                </Form.Group>
              </Form>
            </Card.Body>
          </Card>

          <Card className="shadow-sm mb-4">
            <Card.Body>
              <h5 className="mb-3 d-flex align-items-center gap-2">
                <Shield size={18} /> Privacy & Security
              </h5>
              <Button
                variant="outline-primary"
                className="mb-2 w-100"
                onClick={() => setShowPasswordModal(true)}
              >
                Change Password
              </Button>
              <Button
                variant="outline-danger"
                className="w-100"
                onClick={() => setShowDeleteModal(true)}
              >
                Delete Account
              </Button>
            </Card.Body>
          </Card>

          <Card className="shadow-sm">
            <Card.Body>
              <h5 className="mb-3 d-flex align-items-center gap-2">
                <Globe size={18} /> Preferences
              </h5>
              <Form>
                <Form.Check
                  type="switch"
                  label={
                    <span className="d-flex align-items-center gap-1">
                      <Moon size={14} /> Dark Mode
                    </span>
                  }
                  checked={settings.darkMode}
                  onChange={(e) => setSettings({ ...settings, darkMode: e.target.checked })}
                  className="mb-3"
                />
              </Form>
              <Button variant="primary" className="mt-3 w-100" onClick={handleSave} disabled={saving}>
                <Save size={18} className="me-2" />
                Save Settings
              </Button>
            </Card.Body>
          </Card>
        </Col>
      </Row>

      {/* Change Password Modal */}
      <Modal show={showPasswordModal} onHide={() => setShowPasswordModal(false)} centered>
        <Modal.Header closeButton>
          <Modal.Title>Change Password</Modal.Title>
        </Modal.Header>
        <Form onSubmit={handleChangePassword}>
          <Modal.Body>
            {passwordError && <Alert variant="danger">{passwordError}</Alert>}
            <Form.Group className="mb-3">
              <Form.Label>Current Password</Form.Label>
              <Form.Control
                type="password"
                value={passwordForm.currentPassword}
                onChange={(e) => setPasswordForm({ ...passwordForm, currentPassword: e.target.value })}
                required
              />
            </Form.Group>
            <Form.Group className="mb-3">
              <Form.Label>New Password</Form.Label>
              <Form.Control
                type="password"
                value={passwordForm.newPassword}
                onChange={(e) => setPasswordForm({ ...passwordForm, newPassword: e.target.value })}
                required
              />
            </Form.Group>
            <Form.Group className="mb-3">
              <Form.Label>Confirm New Password</Form.Label>
              <Form.Control
                type="password"
                value={passwordForm.confirmPassword}
                onChange={(e) => setPasswordForm({ ...passwordForm, confirmPassword: e.target.value })}
                required
              />
            </Form.Group>
          </Modal.Body>
          <Modal.Footer>
            <Button variant="secondary" onClick={() => setShowPasswordModal(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" disabled={changingPassword}>
              {changingPassword ? "Updating..." : "Update Password"}
            </Button>
          </Modal.Footer>
        </Form>
      </Modal>

      {/* Delete Account Modal */}
      <Modal show={showDeleteModal} onHide={() => setShowDeleteModal(false)} centered>
        <Modal.Header closeButton>
          <Modal.Title>Delete Account</Modal.Title>
        </Modal.Header>
        <Modal.Body>
          <Alert variant="danger" className="mb-0">
            <AlertTriangle className="me-2" />
            This will permanently delete your account and all associated tasks.
            This action cannot be undone.
          </Alert>
        </Modal.Body>
        <Modal.Footer>
          <Button variant="secondary" onClick={() => setShowDeleteModal(false)}>
            Cancel
          </Button>
          <Button variant="danger" onClick={handleDeleteAccount} disabled={deleting}>
            {deleting ? "Deleting..." : "Delete My Account"}
          </Button>
        </Modal.Footer>
      </Modal>
    </Container>
  );
};

export default Settings;
