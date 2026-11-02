package team.anonyms.stockcalculator.riskmetricservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
public class HypotheticalTrade {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false)
    @NotNull
    private Scenario scenario;

    @Setter
    @NotNull
    private String isin;

    @Setter
    @NotNull
    private Integer positionSize;
}
