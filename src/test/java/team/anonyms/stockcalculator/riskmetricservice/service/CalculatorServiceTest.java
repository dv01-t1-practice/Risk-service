package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The bond is OFZ 26238 of the fixture {@code bond/SU26238RMFS4.json}: 100 bonds have DV01 of -31.45 rubles, see
 * {@code BondAnalyticsTest}
 */
@QuarkusComponentTest
class CalculatorServiceTest {
    private static final ObjectMapper FIXTURE_READER = new ObjectMapper().findAndRegisterModules();
    private static final Instant PREVIOUS_CALCULATION = Instant.parse("2026-01-01T00:00:00Z");

    @InjectMock
    RiskMetricCalculationResultRepository riskMetricCalculationResultRepository;

    @InjectMock
    Dv01CalculationResultRepository dv01CalculationResultRepository;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @InjectMock
    ObjectMapper objectMapper;

    @Inject
    CalculatorService calculatorService;

    @Test
    void rejectsDv01OfInstrumentThatIsNotBond() {
        TestData data = testData("SHARE");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> calculatorService.calculateRiskMetrics(data.trade(), data.snapshot()));

        assertEquals("DV01 can be calculated only for bonds; type=SHARE", exception.getMessage());
        verifyNoInteractions(riskMetricCalculationResultRepository, dv01CalculationResultRepository, objectMapper);
    }

    @Test
    void calculatesNothingWithoutRequestedRiskMetrics() {
        TestData data = testData("BOND");
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(data.trade())).thenReturn(List.of());

        calculatorService.calculateRiskMetrics(data.trade(), data.snapshot());

        verifyNoInteractions(riskMetricCalculationResultRepository, dv01CalculationResultRepository, objectMapper);
    }

    @Test
    void createsDv01CalculationWithExpectedValues() {
        TestData data = testData("BOND");
        Instant startedAt = Instant.now();

        calculatorService.calculateRiskMetrics(data.trade(), data.snapshot());

        ArgumentCaptor<RiskMetricCalculationResult> resultCaptor =
                ArgumentCaptor.forClass(RiskMetricCalculationResult.class);
        ArgumentCaptor<Dv01CalculationResult> dv01Captor =
                ArgumentCaptor.forClass(Dv01CalculationResult.class);
        verify(riskMetricCalculationResultRepository).persist(resultCaptor.capture());
        verify(dv01CalculationResultRepository).persist(dv01Captor.capture());

        RiskMetricCalculationResult result = resultCaptor.getValue();
        assertSame(data.riskMetric(), result.getRiskMetric());
        assertEquals(data.snapshot().id(), result.getInstrumentSnapshotId());
        assertNotNull(result.getCalculatedAt());
        assertFalse(result.getCalculatedAt().isBefore(startedAt));
        assertClose(-31.4525814834, result.getCalculatedRiskMetric(), 1e-6);

        Dv01CalculationResult dv01Result = dv01Captor.getValue();
        assertSame(result, dv01Result.getRiskMetricCalculationResult());
        assertClose(54_693.0, dv01Result.getFairValueInRubles(), 1e-9);
        assertClose(5.7536678101, dv01Result.getAppliedModifiedDuration(), 1e-9);
        assertClose(58.339715224, dv01Result.getAppliedConvexity(), 1e-6);
    }

    @Test
    void updatesExistingDv01CalculationWithExpectedValues() {
        TestData data = testData("BOND");
        RiskMetricCalculationResult existingResult = RiskMetricCalculationResult.builder()
                .riskMetricId(data.riskMetric().getId())
                .riskMetric(data.riskMetric())
                .instrumentSnapshotId(UUID.randomUUID())
                .calculatedRiskMetric(BigDecimal.ONE)
                .calculatedAt(PREVIOUS_CALCULATION)
                .build();
        Dv01CalculationResult existingDv01 = Dv01CalculationResult.builder()
                .riskMetricCalculationResultId(data.riskMetric().getId())
                .riskMetricCalculationResult(existingResult)
                .fairValueInRubles(BigDecimal.ONE)
                .appliedModifiedDuration(BigDecimal.ONE)
                .appliedConvexity(BigDecimal.ONE)
                .build();
        when(riskMetricCalculationResultRepository.findById(data.riskMetric().getId())).thenReturn(existingResult);
        when(dv01CalculationResultRepository.findById(data.riskMetric().getId())).thenReturn(existingDv01);

        calculatorService.calculateRiskMetrics(data.trade(), data.snapshot());

        // Managed entities are changed in place, so nothing is persisted again
        verify(riskMetricCalculationResultRepository, never()).persist(any(RiskMetricCalculationResult.class));
        verify(dv01CalculationResultRepository, never()).persist(any(Dv01CalculationResult.class));
        assertEquals(data.snapshot().id(), existingResult.getInstrumentSnapshotId());
        assertFalse(existingResult.getCalculatedAt().equals(PREVIOUS_CALCULATION));
        assertClose(-31.4525814834, existingResult.getCalculatedRiskMetric(), 1e-6);
        assertClose(54_693.0, existingDv01.getFairValueInRubles(), 1e-9);
        assertClose(5.7536678101, existingDv01.getAppliedModifiedDuration(), 1e-9);
        assertClose(58.339715224, existingDv01.getAppliedConvexity(), 1e-6);
    }

    /**
     * A trade of 100 bonds with DV01 requested, and a snapshot of the instrument of the given type
     */
    private TestData testData(String instrumentType) {
        Scenario scenario = Scenario.builder().id(UUID.randomUUID()).build();
        HypotheticalTrade trade = HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(scenario)
                .isin("SU26238RMFS4")
                .positionSize(100)
                .build();
        RiskMetric riskMetric = RiskMetric.builder()
                .id(UUID.randomUUID())
                .hypotheticalTrade(trade)
                .type(RiskMetric.Type.DV01)
                .build();
        JsonNode instrumentDetails = FIXTURE_READER.createObjectNode();
        ParsingResult.InstrumentSnapshot snapshot = new ParsingResult.InstrumentSnapshot(
                UUID.randomUUID(),
                instrumentType,
                trade.getIsin(),
                "SU26238RMFS4",
                "TQOB",
                "OFZ 26238",
                "OFZ-PD 26238",
                "MOEX",
                Instant.now(),
                instrumentDetails
        );

        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(riskMetric));
        when(objectMapper.convertValue(instrumentDetails, BondDetails.class)).thenReturn(fixture("SU26238RMFS4"));

        return new TestData(trade, riskMetric, snapshot);
    }

    private static BondDetails fixture(String secId) {
        try (InputStream inputStream = CalculatorServiceTest.class.getResourceAsStream("/bond/" + secId + ".json")) {
            return FIXTURE_READER.readValue(inputStream, BondDetails.class);
        } catch (IOException e) {
            throw new IllegalStateException("Fixture cannot be read: " + secId, e);
        }
    }

    private static void assertClose(double expected, BigDecimal actual, double tolerance) {
        assertNotNull(actual);
        assertEquals(expected, actual.doubleValue(), tolerance);
    }

    private record TestData(
            HypotheticalTrade trade,
            RiskMetric riskMetric,
            ParsingResult.InstrumentSnapshot snapshot
    ) {
    }
}
