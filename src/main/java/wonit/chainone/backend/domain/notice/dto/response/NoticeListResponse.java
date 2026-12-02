package wonit.chainone.backend.domain.notice.dto.response;

import java.time.LocalDate;
import java.util.List;

public record NoticeListResponse(
        List<Notice> notices,
        List<Rule> rules
) {
    public record Notice(
            Long noticeId,
            String kind,
            String title,
            List<String> audience,
            LocalDate postedAt,
            String author,
            Long companyId,
            List<String> body
    ) {
    }

    public record Rule(
            Integer no,
            String title,
            List<String> body
    ) {
    }
}
