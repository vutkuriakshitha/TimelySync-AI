// src/components/common/ModelSourceNote.jsx
import React from "react";
import { Cpu } from "lucide-react";

/**
 * Turns a modelVersion string from the AI service into a short, honest caption
 * so the user can see which engine produced a result.
 *   fallback-v1          -> backend's rule-based estimate (AI service unreachable)
 *   llm-<provider>-...   -> LLM document reader with grounding checks
 *   anything else        -> one of the trained scikit-learn models
 */
export const describeModel = (modelVersion) => {
  if (!modelVersion) return null;
  if (modelVersion.startsWith("fallback")) {
    return {
      label: "Estimate only: the AI service was unavailable",
      tone: "text-warning",
    };
  }
  if (modelVersion.startsWith("overdue-rule")) {
    return { label: "Deadline has passed, so the task is marked as missed", tone: "text-danger" };
  }
  if (modelVersion.startsWith("llm-")) {
    const provider = modelVersion.split("-")[1] || "LLM";
    return { label: `Read by LLM (${provider}), checked against the document`, tone: "text-success" };
  }
  if (modelVersion.startsWith("deadline-ml")) {
    return { label: "Classic ML pipeline (LLM not used)", tone: "text-muted" };
  }
  return { label: `ML model: ${modelVersion}`, tone: "text-muted" };
};

const ModelSourceNote = ({ modelVersion, className = "" }) => {
  const info = describeModel(modelVersion);
  if (!info) return null;
  return (
    <div className={`small d-flex align-items-center gap-1 ${info.tone} ${className}`}>
      <Cpu size={12} />
      <span>{info.label}</span>
    </div>
  );
};

export default ModelSourceNote;
