package team.anonyms.dv01.riskservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@Entity
@Table(name = "scenarios")
public class Scenario {
    public enum ScenarioStatus {
        CREATED,
        PARSING,
        CALCULATING,
        CALCULATED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @NotNull
    private String name;

    @NotNull
    private UUID ownerId;

    @ManyToOne(optional = false)
    @NotNull
    private ScenarioStatus status;

    @UpdateTimestamp
    @NotNull
    private Instant updatedAt;
}
