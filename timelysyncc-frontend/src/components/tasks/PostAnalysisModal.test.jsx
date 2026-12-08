import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import PostAnalysisModal from "./PostAnalysisModal";

const renderModal = (analysis) =>
  render(
    <MemoryRouter>
      <PostAnalysisModal show onHide={() => {}} analysis={analysis} task={{ title: "Essay" }} />
    </MemoryRouter>,
  );

test("late task shows readable likely causes", () => {
  renderModal({
    completedOnTime: false,
    daysLate: 2,
    causes: [{ type: "UNDERESTIMATED_EFFORT", percentage: 60, description: "Needed more effort." }],
    recommendation: "Pad your estimate.",
    modelVersion: "postanalysis-rf-v1",
  });
  expect(screen.getByText("Underestimated effort")).toBeInTheDocument();
  expect(screen.getByText(/2 days after the deadline/)).toBeInTheDocument();
  expect(screen.queryByText("UNDERESTIMATED_EFFORT")).not.toBeInTheDocument();
});

test("on-time task shows no causes section", () => {
  renderModal({
    completedOnTime: true,
    daysLate: 0,
    causes: [],
    recommendation: "Keep it up!",
    modelVersion: "postanalysis-rf-v1",
  });
  expect(screen.getByText("Completed on time")).toBeInTheDocument();
  expect(screen.queryByText(/Likely causes/)).not.toBeInTheDocument();
});
