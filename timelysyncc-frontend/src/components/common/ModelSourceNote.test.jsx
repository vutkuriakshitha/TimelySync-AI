import { describeModel } from "./ModelSourceNote";

test("labels each AI engine honestly", () => {
  expect(describeModel("fallback-v1").label).toMatch(/AI service was unavailable/);
  expect(describeModel("llm-gemini-x+grounding-v1").label).toMatch(/Read by LLM \(gemini\)/);
  expect(describeModel("deadline-ml-v10").label).toMatch(/Classic ML pipeline/);
  expect(describeModel("overdue-rule-v1").label).toMatch(/Deadline has passed/);
  expect(describeModel("failure-rf-v1").label).toBe("ML model: failure-rf-v1");
  expect(describeModel(undefined)).toBeNull();
});
