import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import ImpactSimulationModal from "./ImpactSimulationModal";
import taskService from "../../services/taskService";

jest.mock("../../services/taskService", () => ({
  __esModule: true,
  default: { getImpactSimulation: jest.fn() },
}));

const task = { id: "t1", title: "DBMS assignment", category: "ACADEMIC" };

const renderModal = () =>
  render(
    <MemoryRouter>
      <ImpactSimulationModal show onHide={() => {}} task={task} />
    </MemoryRouter>,
  );

test("fetches the impact prediction and shows the consequences", async () => {
  taskService.getImpactSimulation.mockResolvedValue({
    data: {
      severityLevel: "CRITICAL",
      modelVersion: "impact-rf-v1",
      consequences: [
        { description: "Risk of failing the course", probabilityPercent: 58 },
        { description: "Grade penalty", probabilityPercent: 33 },
      ],
    },
  });

  renderModal();

  expect(await screen.findByText(/Severity level: CRITICAL/)).toBeInTheDocument();
  expect(screen.getByText("Risk of failing the course")).toBeInTheDocument();
  expect(screen.getByText("58% likely")).toBeInTheDocument();
  expect(screen.getByText(/impact-rf-v1/)).toBeInTheDocument();
  expect(taskService.getImpactSimulation).toHaveBeenCalledWith("t1");
});

test("shows an error message when the request fails", async () => {
  taskService.getImpactSimulation.mockRejectedValue({
    response: { data: { message: "Server is waking up" } },
  });

  renderModal();

  expect(await screen.findByText("Server is waking up")).toBeInTheDocument();
});
