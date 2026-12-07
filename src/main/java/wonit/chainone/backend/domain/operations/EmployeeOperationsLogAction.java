package wonit.chainone.backend.domain.operations;

public enum EmployeeOperationsLogAction {
    VIEW_EVALUATION("조회"),
    APPROVE("승인"),
    REJECT("반려"),
    SIGNUP_APPROVE("가입 승인"),
    SIGNUP_REJECT("가입 반려");

    private final String label;

    EmployeeOperationsLogAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
