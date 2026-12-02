package wonit.chainone.backend.domain.operations;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.global.common.BaseEntity;

@Entity
@Table(name = "operations_settings_revision")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OperationsSettingsRevision extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private Long id;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String settingsJson;

    public OperationsSettingsRevision(String settingsJson) {
        this.settingsJson = settingsJson;
    }
}
