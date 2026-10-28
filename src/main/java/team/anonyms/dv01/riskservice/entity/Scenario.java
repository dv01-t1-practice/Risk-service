package team.anonyms.dv01.riskservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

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

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @NotNull
    private ScenarioStatus status;

    @UpdateTimestamp
    @NotNull
    private Instant updatedAt;
}
