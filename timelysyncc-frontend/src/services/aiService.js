import api from "./api";

const AI_TIMEOUT_MS = 90000;

const aiService = {
  getFailurePredictions: () => api.get("/ai/failure-predictions"),

  // The AI service may wait on an LLM before falling back to the classic
  // pipeline, so these calls get more time than the 20 s default.
  smartIntake: (text) =>
    api.post("/ai/smart-intake", { text }, { timeout: AI_TIMEOUT_MS }),

  extractDeadlines: (text, documentName) =>
    api.post(
      "/ai/deadline-extraction",
      { text, documentName },
      { timeout: AI_TIMEOUT_MS },
    ),

  extractDocumentDeadlines: (file) => {
    const formData = new FormData();
    formData.append("file", file);
    return api.post("/ai/document-deadlines", formData, {
      headers: { "Content-Type": "multipart/form-data" },
      timeout: 120000,
    });
  },
};

export default aiService;
