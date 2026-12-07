package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class CompanyPasswordServiceTest {
    @Mock CompanyRepository companyRepository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks CompanyPasswordService service;

    private Company company() {
        return Company.builder().password("old-hash").build();
    }

    @Test
    void changesPasswordWhenCurrentMatches() {
        Company company = company();
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(passwordEncoder.matches("oldPassword1!", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("newPassword1!")).thenReturn("new-hash");

        service.changePassword(1L, "oldPassword1!", "newPassword1!");

        assertEquals("new-hash", company.getPassword());
    }

    @Test
    void rejectsWrongCurrentPassword() {
        Company company = company();
        when(companyRepository.findById(1L)).thenReturn(Optional.of(company));
        when(passwordEncoder.matches("wrong", "old-hash")).thenReturn(false);

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.changePassword(1L, "wrong", "newPassword1!"));

        assertEquals(GeneralErrorCode.INVALID_PARAMETER, error.getErrorCode());
        assertEquals("old-hash", company.getPassword());
        verify(passwordEncoder, never()).encode("newPassword1!");
    }

    @Test
    void rejectsUnknownCompany() {
        when(companyRepository.findById(9L)).thenReturn(Optional.empty());

        GeneralException error = assertThrows(GeneralException.class,
                () -> service.changePassword(9L, "a", "b"));

        assertEquals(GeneralErrorCode.USER_NOT_FOUND, error.getErrorCode());
    }
}
