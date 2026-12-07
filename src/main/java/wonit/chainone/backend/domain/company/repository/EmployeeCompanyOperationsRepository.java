package wonit.chainone.backend.domain.company.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import wonit.chainone.backend.domain.company.dto.response.CompanyAccountResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationDetailResponse.TermConsent;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse;
import wonit.chainone.backend.domain.company.dto.response.SignupApplicationSummaryResponse.OptionalConsents;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

@Repository
@RequiredArgsConstructor
public class EmployeeCompanyOperationsRepository {
    private final JdbcClient jdbcClient;

    public List<SignupApplicationSummaryResponse> findSignupApplications(
            List<CompanyStatus> statuses, String companyName) {
        return jdbcClient.sql("""
                select id as company_id, company_name, login_id, business_number as business_no, ceo_name, industry, created_at, status
                from company
                where status in (:statuses)
                  and (:companyName = '' or locate(lower(:companyName), lower(company_name)) > 0)
                order by created_at desc, id desc
                """)
                .param("statuses", statuses.stream().map(CompanyStatus::name).toList())
                .param("companyName", companyName)
                .query((row, rowNum) -> new SignupApplicationSummaryResponse(
                        row.getLong("company_id"), row.getString("company_name"), row.getString("login_id"),
                        row.getString("business_no"), row.getString("ceo_name"), row.getString("industry"),
                        row.getObject("created_at", LocalDateTime.class), new OptionalConsents(null, null),
                        CompanyStatus.valueOf(row.getString("status")), null, null, null))
                .list();
    }

    public Optional<SignupCompany> findSignupCompany(long companyId) {
        return jdbcClient.sql("""
                select c.created_at, c.status, c.company_name, c.business_number as business_no, c.ceo_name, c.industry, c.address, c.login_id,
                       exists (select 1 from company other
                               where other.id <> c.id
                                 and replace(other.business_number, '-', '') = replace(c.business_number, '-', '')) as duplicate_number,
                       exists (select 1 from company other
                               where other.id <> c.id and other.login_id = c.login_id) as duplicate_login
                from company c
                where c.id = :companyId
                """)
                .param("companyId", companyId)
                .query((row, rowNum) -> new SignupCompany(row.getObject("created_at", LocalDateTime.class),
                        CompanyStatus.valueOf(row.getString("status")), row.getString("company_name"),
                        row.getString("business_no"), row.getString("ceo_name"), row.getString("industry"),
                        row.getString("address"), row.getString("login_id"), row.getBoolean("duplicate_number"),
                        row.getBoolean("duplicate_login")))
                .optional();
    }

    public List<TermConsent> findSignupTerms(long companyId) {
        return jdbcClient.sql("""
                select t.id as term_id, t.term_title, t.is_required, ct.is_agreed
                from term t
                left join company_term ct on ct.term_id = t.id and ct.company_id = :companyId
                where t.is_active = true or ct.term_id is not null
                order by t.id
                """)
                .param("companyId", companyId)
                .query((row, rowNum) -> new TermConsent(
                        row.getLong("term_id"), row.getString("term_title"), row.getObject("is_required", Boolean.class),
                        row.getObject("is_agreed", Boolean.class)))
                .list();
    }

    public int updatePendingStatus(long companyId, CompanyStatus status) {
        return jdbcClient.sql("""
                update company
                set status = :status
                where id = :companyId and status = 'PENDING'
                """)
                .param("status", status.name())
                .param("companyId", companyId)
                .update();
    }

    public boolean exists(long companyId) {
        return jdbcClient.sql("select id from company where id = :companyId")
                .param("companyId", companyId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    public List<CompanyAccountResponse> findCompanyAccounts(String query, String numberQuery, boolean lockedOnly) {
        return jdbcClient.sql("""
                select id as company_id, login_id, business_number as business_no, company_name, status, coalesce(login_fail_count, 0) as login_fail_count, coalesce(locked, false) as locked
                from company
                where (:lockedOnly = false or coalesce(locked, false) = true)
                  and (:query = ''
                       or locate(lower(:query), lower(company_name)) > 0
                       or locate(lower(:query), lower(login_id)) > 0
                       or locate(:query, business_number) > 0
                       or (:numberQuery <> '' and locate(:numberQuery, replace(business_number, '-', '')) > 0))
                order by id desc
                """)
                .param("query", query)
                .param("numberQuery", numberQuery)
                .param("lockedOnly", lockedOnly)
                .query((row, rowNum) -> new CompanyAccountResponse(
                        row.getLong("company_id"), row.getString("login_id"), row.getString("business_no"),
                        row.getString("company_name"), CompanyStatus.valueOf(row.getString("status")),
                        row.getInt("login_fail_count"), row.getBoolean("locked")))
                .list();
    }

    public record SignupCompany(LocalDateTime createdAt, CompanyStatus status, String companyName, String businessNo,
                                String ceoName, String industry, String address, String loginId,
                                boolean duplicateNumber, boolean duplicateLogin) {
    }
}
