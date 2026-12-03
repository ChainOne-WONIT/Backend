package wonit.chainone.backend.domain.company.enums;

import lombok.Getter;

@Getter
public enum Industry {
    AUTO_PARTS("자동차 부품 제조"),
    METAL_PROCESSING("금속 가공"),
    PLATING_SURFACE_TREATMENT("도금·표면처리"),
    MATERIAL_CUTTING("소재 절단"),
    PLASTIC_INJECTION("플라스틱 사출"),
    ELECTRONIC_PARTS("전장 부품"),
    OTHER_MANUFACTURING("기타 제조");

    private final String label;

    Industry(String label) {
        this.label = label;
    }
}
