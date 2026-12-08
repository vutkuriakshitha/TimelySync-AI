// src/components/tasks/PostAnalysisModal.jsx
import React from "react";
import { Modal, Button, ProgressBar, Alert, Badge } from "react-bootstrap";
import { useNavigate } from "react-router-dom";
import { CheckCircle, XCircle, Target, Brain, AlertCircle } from "lucide-react";
import ModelSourceNote from "../common/ModelSourceNote";

// Readable names for the root-cause classes the post-analysis model predicts.
const CAUSE_LABELS = {
  TIME_MANAGEMENT: "Time management",
  UNDERESTIMATED_EFFORT: "Underestimated effort",
  PRIORITY_CONFLICT: "Competing priorities",
  EXTERNAL_BLOCKER: "Outside blocker",
  PROCRASTINATION: "Started too late",
};

const causeLabel = (type) =>
  CAUSE_LABELS[type] ||
  (type || "")
    .toLowerCase()
    .replace(/_/g, " ")
    .replace(/^\w/, (c) => c.toUpperCase());

const PostAnalysisModal = ({ show, onHide, analysis, task }) => {
  const navigate = useNavigate();
  if (!analysis) return null;

  const taskTitle = task?.title || "this task";
  const daysLate = analysis.daysLate || 0;
  const verdict = analysis.completedOnTime
    ? {
        icon: <CheckCircle size={32} className="text-success" />,
        title: "Completed on time",
        message: `You finished "${taskTitle}" before the deadline. Great job!`,
        variant: "success",
      }
    : {
        icon: <XCircle size={32} className="text-danger" />,
        title: "Completed late",
        message: `You finished "${taskTitle}" ${daysLate} day${daysLate === 1 ? "" : "s"} after the deadline. Here's what probably caused it.`,
        variant: "danger",
      };

  const hasCauses = !analysis.completedOnTime && analysis.causes?.length > 0;

  const handleCreateSimilar = () => {
    onHide();
    const params = new URLSearchParams();
    if (task?.category) params.set("category", task.category);
    if (task?.title) params.set("title", task.title);
    navigate(`/create-task?${params.toString()}`);
  };

  return (
    <Modal show={show} onHide={onHide} size="lg" centered>
      <Modal.Header closeButton className={`bg-${verdict.variant} text-white`}>
        <Modal.Title className="d-flex align-items-center gap-2">
          Post-Deadline Analysis
        </Modal.Title>
      </Modal.Header>
      <Modal.Body className="p-4">
        <div className="text-center mb-4">
          <div className="mb-3">{verdict.icon}</div>
          <h4>{verdict.title}</h4>
          <p className="text-muted">{verdict.message}</p>
        </div>

        {hasCauses && (
          <>
            <Alert variant="info" className="mb-3 d-flex align-items-center">
              <Brain size={18} className="me-2 flex-shrink-0" />
              <span>
                <strong>Likely causes (model estimate).</strong> These are the most
                probable reasons according to the model, not certainties.
              </span>
            </Alert>

            {analysis.causes.map((cause, idx) => (
              <div key={idx} className="mb-3">
                <div className="d-flex justify-content-between mb-1">
                  <div className="d-flex align-items-center gap-2">
                    <AlertCircle size={14} className="text-warning" />
                    <span className="fw-medium">{causeLabel(cause.type)}</span>
                  </div>
                  <Badge bg="secondary" pill>
                    {cause.percentage}%
                  </Badge>
                </div>
                <ProgressBar now={cause.percentage} variant="warning" style={{ height: "6px" }} />
                <p className="small text-muted mt-1 mb-0">{cause.description}</p>
              </div>
            ))}
          </>
        )}

        {analysis.recommendation && (
          <Alert variant="success" className="mb-3">
            <Target size={18} className="me-2" />
            <strong>{hasCauses ? "Next time" : "Keep it up"}</strong>
            <p className="mb-0 mt-1">{analysis.recommendation}</p>
          </Alert>
        )}

        <ModelSourceNote modelVersion={analysis.modelVersion} />

        <div className="d-flex gap-2 mt-4">
          <Button variant="outline-primary" onClick={onHide} className="flex-grow-1">
            Close
          </Button>
          <Button variant="primary" className="flex-grow-1" onClick={handleCreateSimilar}>
            <Target size={16} className="me-2" />
            Create Similar Task
          </Button>
        </div>
      </Modal.Body>
    </Modal>
  );
};

export default PostAnalysisModal;
