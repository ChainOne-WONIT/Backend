package wonit.chainone.backend.domain.company.repository;

import java.util.Arrays;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Pageable;
import wonit.chainone.backend.domain.company.batch.RiskAssessmentTarget;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyDetailResponse;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.enums.Industry;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.company.entity.Company;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    Optional<Company> findByLoginId(String loginId);
    boolean existsByLoginId(String loginId);
    boolean existsByBusinessNumber(String businessNumber);

    long countByStatus(CompanyStatus status);

    /**
     * 위험등급 평가 대상 기업을 afterId 다음부터 id 순서로 한 페이지씩 조회합니다.
     * AI 서버가 종목코드로 기업을 찾으므로 종목코드가 없는 기업(비상장 등)은 제외합니다.
     */
    @Query("""
            select new wonit.chainone.backend.domain.company.batch.RiskAssessmentTarget(c.id, c.stockCode)
            from Company c
            where c.status = :status and c.id > :afterId
              and c.stockCode is not null and c.stockCode <> ''
            order by c.id
            """)
    List<RiskAssessmentTarget> findRiskAssessmentTargets(@Param("status") CompanyStatus status,
                                                         @Param("afterId") Long afterId, Pageable pageable);

    /** 종목코드가 없어 위험등급 평가에서 빠지는 기업 수. 배치 실행 때마다 로그와 실행 이력에 남깁니다. */
    @Query("""
            select count(c) from Company c
            where c.status = :status and (c.stockCode is null or c.stockCode = '')
            """)
    long countWithoutStockCode(@Param("status") CompanyStatus status);

    /** 상태별 기업 최근 신청 순 (운영 알림: 가입 승인 대기) */
    List<Company> findByStatusOrderByCreatedAtDescIdDesc(CompanyStatus status, Pageable pageable);

    /** 기업명에 검색어가 들어간 기업 id. trade DB 조회 대상을 좁힐 때 씁니다. */
    @Query("""
            select c.id from Company c
            where lower(c.companyName) like lower(concat('%', :companyName, '%'))
            """)
    List<Long> findIdsByCompanyNameContaining(@Param("companyName") String companyName);

    @Query("""
            select new wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse(
                c.id, c.companyName, c.businessNumber)
            from Company c
            where c.status = :status and c.id <> :companyId
            order by c.id
            """)
    List<CounterpartyResponse> findCounterparties(@Param("companyId") Long companyId,
                                                  @Param("status") CompanyStatus status);

    /**
     * 이벤트 신호를 등록할 기업 검색. 기업명 일부(대소문자 무시) 또는 사업자번호 숫자 일부(하이픈 무시)로 찾습니다.
     * 검색어가 비면 전체에서 기업명 순으로 앞쪽만 돌려줍니다.
     */
    @Query("""
            select new wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse(
                c.id, c.companyName, c.businessNumber)
            from Company c
            where c.status = :status
              and (:keyword = '' or locate(lower(:keyword), lower(c.companyName)) > 0
                   or (:digits <> '' and locate(:digits, replace(c.businessNumber, '-', '')) > 0))
            order by c.companyName, c.id
            """)
    List<CounterpartyResponse> searchEventTargets(@Param("status") CompanyStatus status,
            @Param("keyword") String keyword, @Param("digits") String digits, Pageable pageable);

    default List<PublicCompanyResponse> searchCompanies(Long companyId, CompanyStatus status, String query) {
        List<Industry> industries = query == null ? List.of() : Arrays.stream(Industry.values())
                .filter(industry -> industry.getLabel().contains(query))
                .toList();
        return searchCompanies(companyId, status, query, industries);
    }

    @Query("""
            select new wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse(
                c.id, c.companyName, c.ceoName, c.industry, c.businessNumber, c.establishedOn,
                c.address, c.phone, c.companyUrl, c.stockCode)
            from Company c
            where c.status = :status and c.id <> :companyId
              and (:query = '' or locate(:query, c.companyName) > 0
                   or c.industry in :industries or locate(:query, c.businessNumber) > 0
                   or (replace(:query, '-', '') <> '' and
                       locate(replace(:query, '-', ''), replace(c.businessNumber, '-', '')) > 0))
            order by c.id
            """)
    List<PublicCompanyResponse> searchCompanies(@Param("companyId") Long companyId,
            @Param("status") CompanyStatus status, @Param("query") String query,
            @Param("industries") List<Industry> industries);

    @Query("""
            select new wonit.chainone.backend.domain.company.dto.response.PublicCompanyDetailResponse(
                new wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse(
                    c.id, c.companyName, c.ceoName, c.industry, c.businessNumber, c.establishedOn,
                    c.address, c.phone, c.companyUrl, c.stockCode),
                0L, 0L)
            from Company c where c.id = :companyId and c.status = :status
            """)
    Optional<PublicCompanyDetailResponse> findPublicCompanyDetail(@Param("companyId") Long companyId,
            @Param("status") CompanyStatus status);

    // The caller fills order counts from the trade repository after this RDS-only lookup.
    default Optional<PublicCompanyDetailResponse> findPublicDetail(Long companyId, Long viewerId,
                                                                    CompanyStatus status) {
        return findPublicCompanyDetail(companyId, status);
    }
}
