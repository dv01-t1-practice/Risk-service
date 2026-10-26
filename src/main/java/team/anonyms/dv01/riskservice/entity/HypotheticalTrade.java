package team.anonyms.dv01.riskservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@Table(name = "hypothetical_trades")
public class HypotheticalTrade {
    public enum RiskMetricType {
        DV01
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @NotNull
    private Scenario scenario;

    @NotNull
    private String isin;

    @NotNull
    private BigDecimal positionSize;

    @NotNull
    private RiskMetricType riskMetric;

    private Instant calculatedAt;
}
