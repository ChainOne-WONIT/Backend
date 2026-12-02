package wonit.chainone.backend.domain.notice.service;

import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.employee.service.CurrentEmployeeProvider;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.repository.MessageLogRepository;
import wonit.chainone.backend.domain.notice.dto.response.NoticeListResponse;

/**
 * 공지는 log의 공지 기록(action_type NOTICE)으로 만든다.
 * reason의 첫 줄이 제목, 나머지 줄이 본문 문단이다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EmployeeNoticeService {
    // 역할이 ADMIN·REVIEWER 두 가지뿐이라 모든 공지를 전체 공지로 내려준다
    private static final List<String> ALL_AUDIENCE = List.of("심사", "여신", "운영");
    private static final String NOTICE_KIND = "공지";

    private final MessageLogRepository messageLogRepository;
    private final CurrentEmployeeProvider currentEmployeeProvider;

    public NoticeListResponse notices(Jwt jwt) {
        currentEmployeeProvider.require(jwt);
        List<NoticeListResponse.Notice> notices = messageLogRepository.findNotices().stream()
                .map(EmployeeNoticeService::toNotice)
                .toList();
        // 업무 규정은 저장할 곳이 정해지지 않아 빈 목록으로 내려준다
        return new NoticeListResponse(notices, List.of());
    }

    public static NoticeListResponse.Notice toNotice(Log log) {
        List<String> lines = log.getReason() == null ? List.of()
                : Arrays.stream(log.getReason().split("\\R"))
                        .map(String::trim)
                        .filter(line -> !line.isEmpty())
                        .toList();
        String title = lines.isEmpty() ? "" : lines.getFirst();
        List<String> body = lines.isEmpty() ? List.of() : lines.subList(1, lines.size());
        return new NoticeListResponse.Notice(
                log.getId(),
                NOTICE_KIND,
                title,
                ALL_AUDIENCE,
                log.getCreatedAt() == null ? null : log.getCreatedAt().toLocalDate(),
                log.getEmployee() == null ? null : log.getEmployee().getName(),
                log.getCompany() == null ? null : log.getCompany().getId(),
                body);
    }
}
