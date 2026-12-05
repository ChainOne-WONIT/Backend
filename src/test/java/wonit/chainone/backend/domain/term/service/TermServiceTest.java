package wonit.chainone.backend.domain.term.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.term.dto.response.TermListResponse;
import wonit.chainone.backend.domain.term.dto.response.TermResponse;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.TermRepository;

@ExtendWith(MockitoExtension.class)
class TermServiceTest {
    @Mock TermRepository termRepository;
    @InjectMocks TermService service;

    private Term term(Long id, String type) {
        Term term = Term.builder().termType(type).version("1.0").termTitle("서비스 이용약관")
                .termUrl("https://chainone.example/terms/service-1.0").active(true).required(true).build();
        ReflectionTestUtils.setField(term, "id", id);
        return term;
    }

    @Test
    void returnsAllActiveTermsWithoutType() {
        when(termRepository.findAllByActiveTrueOrderById()).thenReturn(List.of(term(1L, "SERVICE")));

        TermListResponse response = service.getTerms(null);

        assertEquals(List.of(new TermResponse(1L, "SERVICE", "1.0", "서비스 이용약관",
                "https://chainone.example/terms/service-1.0")), response.terms());
    }

    @Test
    void blankTypeMeansAll() {
        when(termRepository.findAllByActiveTrueOrderById()).thenReturn(List.of());

        assertEquals(List.of(), service.getTerms(" ").terms());
        verify(termRepository).findAllByActiveTrueOrderById();
        verifyNoMoreInteractions(termRepository);
    }

    @Test
    void filtersByType() {
        when(termRepository.findAllByActiveTrueAndTermTypeOrderById("SERVICE"))
                .thenReturn(List.of(term(1L, "SERVICE")));

        assertEquals(1, service.getTerms("SERVICE").terms().size());
    }

    @Test
    void unknownTypeReturnsEmptyList() {
        when(termRepository.findAllByActiveTrueAndTermTypeOrderById("NOPE")).thenReturn(List.of());

        assertEquals(List.of(), service.getTerms("NOPE").terms());
    }
}
