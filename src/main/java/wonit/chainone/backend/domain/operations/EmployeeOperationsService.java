package wonit.chainone.backend.domain.operations;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class EmployeeOperationsService {
    private final EmployeeOperationsAccess access;
    private final EntityManager entityManager;
    private final JsonMapper mapper;

    @Transactional
    public OperationsSettings saveSettings(Jwt jwt, OperationsSettings settings) {
        var employee = access.requireAdmin(jwt);
        var revision = new OperationsSettingsRevision(mapper.writeValueAsString(settings));
        entityManager.persist(revision);
        entityManager.persist(Log.builder().employee(employee).actionType(LogActionType.SETTINGS_UPDATE)
                .outcome(LogOutcome.SUCCESS).targetId(revision.getId()).build());
        return settings;
    }

    @Transactional(readOnly = true)
    public List<EmployeeLogResponse> findLogs(Jwt jwt, LocalDate from, LocalDate to, String employeeName,
                                               LogActionType actionType, String target, Integer size) {
        access.requireAdmin(jwt);
        if ((size != null && size <= 0) || (from != null && to != null && from.isAfter(to))) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        // Older records have no target type. Display their stored ID without guessing the domain.
        String targetLabel = """
                case when l.actionType = SETTINGS_UPDATE then '운영 설정'
                     else trim(concat(coalesce(cast(l.targetId as String), ''), ' ', coalesce(c.companyName, '')))
                end
                """;
        String hql = "select l, " + targetLabel + " from Log l join fetch l.employee e left join l.company c "
                + "where locate(lower(:name), lower(coalesce(e.name, ''))) > 0 "
                + "and locate(lower(:target), lower(" + targetLabel + ")) > 0 ";
        if (from != null) hql += "and l.createdAt >= :start ";
        if (to != null) hql += "and l.createdAt < :end ";
        if (actionType != null) hql += "and l.actionType = :action ";
        var query = entityManager.createQuery(hql + "order by l.createdAt desc, l.id desc", Object[].class)
                .setParameter("name", employeeName.strip()).setParameter("target", target.strip());
        if (from != null) query.setParameter("start", from.atStartOfDay());
        if (to != null) query.setParameter("end", to.plusDays(1).atStartOfDay());
        if (actionType != null) query.setParameter("action", actionType);
        if (size != null) query.setMaxResults(size);
        return query.getResultList().stream()
                .map(row -> EmployeeLogResponse.of((Log) row[0], (String) row[1])).toList();
    }
}
