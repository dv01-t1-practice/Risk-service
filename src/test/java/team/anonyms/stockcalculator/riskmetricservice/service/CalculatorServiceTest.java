package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class CalculatorServiceTest {
    @InjectMock
    RiskMetricCalculationResultRepository riskMetricCalculationResultRepository;

    @InjectMock
    Dv01CalculationResultRepository dv01CalculationResultRepository;

    @InjectMock
    ScenarioRepository scenarioRepository;

    @InjectMock
    HypotheticalTradeRepository hypotheticalTradeRepository;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @InjectMock
    ObjectMapper objectMapper;

    @Inject
    CalculatorService calculatorService;

    @Test
    void rejectsUnsupportedInstrumentType() {
        ParsingResult parsingResult = new ParsingResult(
                null, null, "STOCK", null, null, null, null, null, null, null);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> calculatorService.calculateRiskMetric(parsingResult));

        assertEquals("This type of stocks is not supported; type=STOCK", exception.getMessage());
        verifyNoInteractions(scenarioRepository, hypotheticalTradeRepository, riskMetricRepository,
                riskMetricCalculationResultRepository, dv01CalculationResultRepository, objectMapper);
    }

    @Test
    void rejectsBondWithoutRequestedDv01Metric() {
        TestData data = bondTestData();
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(data.trade())).thenReturn(List.of());

        EntityNotFoundException exception = assertThrows(EntityNotFoundException.class,
                () -> calculatorService.calculateRiskMetric(data.parsingResult()));

        assertEquals("riskMetric is not found; type=DV01", exception.getMessage());
        verifyNoInteractions(riskMetricCalculationResultRepository, dv01CalculationResultRepository);
    }

    @Test
    void createsDv01CalculationWithExpectedValues() {
        TestData data = bondTestData();
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(data.trade()))
                .thenReturn(List.of(data.riskMetric()));

        calculatorService.calculateRiskMetric(data.parsingResult());

        ArgumentCaptor<RiskMetricCalculationResult> resultCaptor =
                ArgumentCaptor.forClass(RiskMetricCalculationResult.class);
        ArgumentCaptor<Dv01CalculationResult> dv01Captor =
                ArgumentCaptor.forClass(Dv01CalculationResult.class);
        verify(riskMetricCalculationResultRepository).persist(resultCaptor.capture());
        verify(dv01CalculationResultRepository).persist(dv01Captor.capture());

        RiskMetricCalculationResult result = resultCaptor.getValue();
        Dv01CalculationResult dv01Result = dv01Captor.getValue();
        assertEquals(data.parsingResult().instrumentSnapshotId(), result.getInstrumentSnapshotId());
        assertSame(data.riskMetric(), result.getRiskMetric());
        assertDecimalEquals("-2.296851", result.getCalculatedRiskMetric());
        assertSame(result, dv01Result.getRiskMetricCalculationResult());
        assertDecimalEquals("5745", dv01Result.getFairValueInRubles());
        assertDecimalEquals("-0.0004", dv01Result.getAppliedModifiedDuration());
        assertDecimalEquals("0.0000002", dv01Result.getAppliedConvexity());
    }

    @Test
    void updatesExistingDv01CalculationWithExpectedValues() {
        TestData data = bondTestData();
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(data.trade()))
                .thenReturn(List.of(data.riskMetric()));

        RiskMetricCalculationResult existingResult = RiskMetricCalculationResult.builder()
                .riskMetricId(data.riskMetric().getId())
                .instrumentSnapshotId(UUID.randomUUID())
                .calculatedRiskMetric(BigDecimal.ONE)
                .build();
        Dv01CalculationResult existingDv01 = Dv01CalculationResult.builder()
                .riskMetricCalculationResultId(data.riskMetric().getId())
                .fairValueInRubles(BigDecimal.ONE)
                .appliedModifiedDuration(BigDecimal.ONE)
                .appliedConvexity(BigDecimal.ONE)
                .build();
        when(riskMetricCalculationResultRepository.findById(data.riskMetric().getId()))
                .thenReturn(existingResult);
        when(dv01CalculationResultRepository.findById(data.riskMetric().getId()))
                .thenReturn(existingDv01);

        calculatorService.calculateRiskMetric(data.parsingResult());

        verify(riskMetricCalculationResultRepository).persist(existingResult);
        verify(dv01CalculationResultRepository).persist(existingDv01);
        assertEquals(data.parsingResult().instrumentSnapshotId(), existingResult.getInstrumentSnapshotId());
        assertSame(data.riskMetric(), existingResult.getRiskMetric());
        assertDecimalEquals("-2.296851", existingResult.getCalculatedRiskMetric());
        assertDecimalEquals("5745", existingDv01.getFairValueInRubles());
        assertDecimalEquals("-0.0004", existingDv01.getAppliedModifiedDuration());
        assertDecimalEquals("0.0000002", existingDv01.getAppliedConvexity());
    }

    private TestData bondTestData() {
        UUID scenarioId = UUID.randomUUID();
        Scenario scenario = Scenario.builder().id(scenarioId).build();
        HypotheticalTrade trade = HypotheticalTrade.builder()
                .scenario(scenario)
                .isin("RU000A000000")
                .positionSize(3)
                .build();
        RiskMetric riskMetric = RiskMetric.builder()
                .id(UUID.randomUUID())
                .hypotheticalTrade(trade)
                .type(RiskMetric.Type.DV01)
                .build();
        JsonNode instrumentDetails = new ObjectMapper().createObjectNode();
        ParsingResult parsingResult = new ParsingResult(
                scenarioId,
                trade.getIsin(),
                "BOND",
                UUID.randomUUID(),
                RiskMetric.Type.DV01,
                new BigDecimal("1000"),
                new BigDecimal("95"),
                "USD",
                new BigDecimal("2"),
                instrumentDetails);
        BondDetails bondDetails = new BondDetails(
                "fixed", null, null, new BigDecimal("15"),
                new BigDecimal("4"), new BigDecimal("40"));
        when(scenarioRepository.findById(scenarioId)).thenReturn(scenario);
        when(hypotheticalTradeRepository.findByIsinAndScenario(trade.getIsin(), scenario)).thenReturn(trade);
        when(objectMapper.convertValue(instrumentDetails, BondDetails.class)).thenReturn(bondDetails);
        return new TestData(parsingResult, trade, riskMetric);
    }

    private static void assertDecimalEquals(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private record TestData(ParsingResult parsingResult, HypotheticalTrade trade, RiskMetric riskMetric) {
    }
}
