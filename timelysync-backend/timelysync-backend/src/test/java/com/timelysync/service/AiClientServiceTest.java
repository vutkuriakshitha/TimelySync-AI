package com.timelysync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import com.timelysync.model.ImpactSimulation;
import com.timelysync.model.RiskAnalysis;
import com.timelysync.model.Task;
import com.timelysync.repository.PredictionHistoryRepository;
import com.timelysync.util.TimeUtil;

class AiClientServiceTest {

    private AiClientService service;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        service = new AiClientService();
        ReflectionTestUtils.setField(service, "restTemplate", restTemplate);
        ReflectionTestUtils.setField(service, "predictionHistoryRepository", Mockito.mock(PredictionHistoryRepository.class));
        ReflectionTestUtils.setField(service, "aiServiceUrl", "http://ai");
        ReflectionTestUtils.setField(service, "internalApiKey", "secret");
    }

    private Task task(int hoursFromNow) {
        Task task = new Task();
        task.setId("t1");
        task.setUserId("u1");
        task.setPriority("HIGH");
        task.setCategory("ACADEMIC");
        task.setDueDate(TimeUtil.nowUtc().plusHours(hoursFromNow));
        return task;
    }

    @Test
    void usesTheModelPredictionAndSendsTheInternalKey() {
        server.expect(requestTo("http://ai/predict/failure"))
                .andExpect(header("X-Internal-Api-Key", "secret"))
                .andRespond(withSuccess("""
                        {"probability":68,"riskLevel":"WARNING","riskFactors":["Deadline is less than 24 hours away"],
                         "modelVersion":"failure-rf-v1"}""", MediaType.APPLICATION_JSON));

        RiskAnalysis risk = service.predictFailureRisk(task(20), 0.7, 0.6);

        assertEquals(68, risk.getRiskScore());
        assertEquals("failure-rf-v1", risk.getModelVersion());
        server.verify();
    }

    @Test
    void fallsBackWhenTheAiServiceFails() {
        server.expect(requestTo("http://ai/predict/failure")).andRespond(withServerError());
        RiskAnalysis risk = service.predictFailureRisk(task(20), 0.7, 0.6);
        assertEquals("fallback-v1", risk.getModelVersion());
    }

    @Test
    void fallsBackWhenTheResponseHasAnUnexpectedShape() {
        server.expect(requestTo("http://ai/predict/impact"))
                .andRespond(withSuccess("{\"consequences\":[{\"description\":\"x\"}]}", MediaType.APPLICATION_JSON));
        ImpactSimulation impact = service.predictImpact(task(20), 0.7, 0.6);
        assertEquals("fallback-v1", impact.getModelVersion());
    }

    @Test
    void overdueTasksAreMarkedMissedWithoutCallingTheModel() {
        RiskAnalysis risk = service.predictFailureRisk(task(-5), 0.7, 0.6);
        assertEquals(100, risk.getRiskScore());
        assertEquals(AiClientService.OVERDUE_MODEL_VERSION, risk.getModelVersion());
        server.verify(); // no request was made
    }
}
