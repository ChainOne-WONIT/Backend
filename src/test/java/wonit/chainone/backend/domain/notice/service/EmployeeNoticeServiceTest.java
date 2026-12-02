package wonit.chainone.backend.domain.notice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.CurrentEmployeeProvider;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.MessageLogRepository;
import wonit.chainone.backend.domain.notice.dto.response.NoticeListResponse;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class EmployeeNoticeServiceTest {
    @Mock MessageLogRepository messageLogs;
    @Mock CurrentEmployeeProvider currentEmployee;
    @InjectMocks EmployeeNoticeService service;

    @Test
    void noticesComeFromNoticeLogs() {
        Jwt jwt = mock(Jwt.class);
        Employee author = Employee.builder().name("박서진").build();
        when(currentEmployee.require(jwt)).thenReturn(author);
        Company company = Company.builder().companyName("동진산업(주)").build();
        ReflectionTestUtils.setField(company, "id", 4L);
        Log notice = Log.builder().actionType(LogActionType.NOTICE).outcome(LogOutcome.SUCCESS)
                .reason("경보 단계 기준 변경 (주의 45점 → 50점)\r\n\r\n11월 20일부터 주의 단계 기준을 50점 이상으로 바꿉니다.\n문의는 운영팀으로")
                .employee(author).company(company).build();
        ReflectionTestUtils.setField(notice, "id", 3L);
        ReflectionTestUtils.setField(notice, "createdAt", LocalDateTime.of(2026, 11, 20, 9, 0));
        Log withoutAuthor = Log.builder().actionType(LogActionType.NOTICE).outcome(LogOutcome.SUCCESS)
                .reason(null).build();
        when(messageLogs.findNotices()).thenReturn(List.of(notice, withoutAuthor));

        NoticeListResponse result = service.notices(jwt);

        NoticeListResponse.Notice first = result.notices().getFirst();
        assertEquals(3L, first.noticeId());
        assertEquals("공지", first.kind());
        assertEquals("경보 단계 기준 변경 (주의 45점 → 50점)", first.title());
        assertEquals(List.of("11월 20일부터 주의 단계 기준을 50점 이상으로 바꿉니다.", "문의는 운영팀으로"), first.body());
        assertEquals(List.of("심사", "여신", "운영"), first.audience());
        assertEquals(LocalDate.of(2026, 11, 20), first.postedAt());
        assertEquals("박서진", first.author());
        assertEquals(4L, first.companyId());

        NoticeListResponse.Notice second = result.notices().get(1);
        assertEquals("", second.title());
        assertEquals(List.of(), second.body());
        assertNull(second.author());
        assertEquals(List.of(), result.rules());
    }

    @Test
    void nonEmployeeIsRejectedBeforeQuery() {
        Jwt jwt = mock(Jwt.class);
        when(currentEmployee.require(jwt)).thenThrow(new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED));

        assertThrows(GeneralException.class, () -> service.notices(jwt));
        verifyNoInteractions(messageLogs);
    }
}
