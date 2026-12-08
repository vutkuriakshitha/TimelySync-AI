// src/components/tasks/ImpactSimulationModal.jsx
import React, { useEffect, useState } from "react";
import { Modal, Button, ProgressBar, Alert, Spinner } from "react-bootstrap";
import { useNavigate } from "react-router-dom";
import { AlertTriangle, Briefcase, Award, Calendar } from "lucide-react";
import taskService from "../../services/taskService";
import ModelSourceNote from "../common/ModelSourceNote";

// The impact model returns one of these four severity levels.
const SEVERITY_VARIANT = {
  CRITICAL: "danger",
  HIGH: "warning",
  MEDIUM: "info",
  LOW: "secondary",
};

/**
 * Asks the backend (which asks the AI service's impact model) what is likely to
 * happen if this task's deadline is missed. The prediction is fetched fresh every
 * time the modal opens, so it reflects the task's current due date and priority.
 */
const ImpactSimulationModal = ({ show, onHide, task }) => {
  const navigate = useNavigate();
  const [impact, setImpact] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const taskId = task?.id;

  useEffect(() => {
    if (!show || !taskId) return undefined;
    let cancelled = false;
    setLoading(true);
    setError("");
    setImpact(null);
    taskService
      .getImpactSimulation(taskId)
      .then((response) => {
        if (!cancelled) setImpact(response.data);
      })
      .catch((err) => {
        if (!cancelled) {
          setError(
            err.response?.data?.message ||
              "Could not run the impact simulation right now. Please try again.",
          );
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [show, taskId]);

  if (!task) return null;

  const severityLevel = impact?.severityLevel;
  const variant = SEVERITY_VARIANT[severityLevel] || "info";

  const categoryIcon = () => {
    switch (task.category) {
      case "OPPORTUNITY":
        return <Briefcase size={24} />;
      case "ACADEMIC":
        return <Award size={24} />;
      default:
        return <Calendar size={24} />;
    }
  };

  const handleMakePlan = () => {
    onHide();
    navigate(`/task/${task.id}`);
  };

  return (
    <Modal show={show} onHide={onHide} size="lg" centered>
      <Modal.Header closeButton className={`bg-${variant} text-white`}>
        <Modal.Title className="d-flex align-items-center gap-2">
          <AlertTriangle size={20} />
          Impact Simulation
        </Modal.Title>
      </Modal.Header>
      <Modal.Body className="p-4">
        <div className="text-center mb-4">
          <div className={`d-inline-flex p-3 rounded-circle bg-${variant} bg-opacity-10 mb-3`}>
            {categoryIcon()}
          </div>
          <h4>If you miss "{task.title}"</h4>
          <p className="text-muted">Here's what the impact model predicts</p>
        </div>

        {loading && (
          <div className="text-center py-4" role="status">
            <Spinner animation="border" className="me-2" size="sm" />
            Running the impact model...
          </div>
        )}

        {error && <Alert variant="danger">{error}</Alert>}

        {impact && !loading && (
          <>
            <Alert variant={variant} className="mb-4">
              <AlertTriangle size={16} className="me-2" />
              <strong>Severity level: {severityLevel}</strong>
            </Alert>

            <h6 className="fw-semibold mb-3">Possible consequences</h6>
            {impact.consequences?.map((consequence, idx) => (
              <div key={idx} className="mb-3">
                <div className="d-flex justify-content-between mb-1 gap-2">
                  <span className="fw-medium">{consequence.description}</span>
                  <span
                    className={`text-nowrap text-${consequence.probabilityPercent > 70 ? "danger" : "warning"}`}
                  >
                    {consequence.probabilityPercent}% likely
                  </span>
                </div>
                <ProgressBar
                  now={consequence.probabilityPercent}
                  variant={consequence.probabilityPercent > 70 ? "danger" : "warning"}
                  style={{ height: "8px" }}
                />
              </div>
            ))}

            <div className="bg-light p-3 rounded mt-4">
              <h6 className="fw-semibold mb-2">What you can do now:</h6>
              <ul className="mb-0">
                <li>Break this task into smaller subtasks with their own dates</li>
                <li>Block time on your calendar for it this week</li>
                <li>Start at least 3 to 5 days before the deadline</li>
              </ul>
            </div>

            <ModelSourceNote modelVersion={impact.modelVersion} className="mt-3" />
          </>
        )}
      </Modal.Body>
      <Modal.Footer>
        <Button variant="secondary" onClick={onHide}>
          Close
        </Button>
        <Button variant={variant} onClick={handleMakePlan}>
          Plan subtasks
        </Button>
      </Modal.Footer>
    </Modal>
  );
};

export default ImpactSimulationModal;
