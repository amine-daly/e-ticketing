package com.eticketing.app.analytics;

import com.eticketing.app.account.AccountTypeRepository;
import com.eticketing.app.analytics.AnalyticsDtos.AnalyticsScope;
import com.eticketing.app.user.RoleEnum;
import com.eticketing.app.user.UserType;
import com.eticketing.app.user.UserTypeRepository;
import com.eticketing.app.web.error.ApiExceptions.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.User;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsScopeResolverTest {

    @Mock
    private UserTypeRepository userRepository;
    @Mock
    private AccountTypeRepository accountRepository;
    @Mock
    private HttpServletRequest request;

    private AnalyticsScopeResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new AnalyticsScopeResolver(userRepository, accountRepository);
    }

    @Test
    void adminWithoutFiltersGetsPlatformWideScope() {
        UserType admin = userWith("admin-1", RoleEnum.ADMIN, null, null);
        when(userRepository.findById("admin-1")).thenReturn(Optional.of(admin));
        when(request.getHeader("X-Company-Id")).thenReturn(null);
        when(request.getHeader("X-Pos-Id")).thenReturn(null);

        AnalyticsScope scope = resolver.resolve(principal("admin-1"), request, null, null);

        assertTrue(scope.platformWide());
        assertNull(scope.companyId());
        assertNull(scope.posId());
    }

    @Test
    void companyAdminCannotOverrideCompanyViaHeaderOrParam() {
        UserType companyAdmin = userWith("ca-1", RoleEnum.COMPANY_ADMIN, "comp-A", null);
        when(userRepository.findById("ca-1")).thenReturn(Optional.of(companyAdmin));
        when(request.getHeader("X-Company-Id")).thenReturn("comp-B");
        when(request.getHeader("X-Pos-Id")).thenReturn(null);

        AnalyticsScope scope = resolver.resolve(principal("ca-1"), request, "comp-B", null);

        assertFalse(scope.platformWide());
        assertEquals("comp-A", scope.companyId());
    }

    @Test
    void posAgentIsScopedToAssignedCompanyAndPos() {
        UserType posAgent = userWith("pos-1", RoleEnum.POS_AGENT, "comp-A", "terminal-9");
        when(userRepository.findById("pos-1")).thenReturn(Optional.of(posAgent));
        when(request.getHeader("X-Company-Id")).thenReturn(null);
        when(request.getHeader("X-Pos-Id")).thenReturn(null);

        AnalyticsScope scope = resolver.resolve(principal("pos-1"), request, null, null);

        assertFalse(scope.platformWide());
        assertEquals("comp-A", scope.companyId());
        assertEquals("terminal-9", scope.posId());
    }

    @Test
    void customerIsRejected() {
        UserType customer = userWith("cust-1", RoleEnum.CUSTOMER, null, null);
        when(userRepository.findById("cust-1")).thenReturn(Optional.of(customer));

        assertThrows(ForbiddenException.class,
                () -> resolver.resolve(principal("cust-1"), request, null, null));
    }

    private User principal(String id) {
        return new User(id, "pw", List.of());
    }

    private UserType userWith(String id, RoleEnum role, String companyId, String posId) {
        UserType user = new UserType();
        user.setId(id);
        user.setRole(role);
        if (companyId != null || posId != null) {
            user.setTarget(new UserType.TargetType(companyId, posId));
        }
        return user;
    }
}
