package com.eticketing.app.analytics;

import com.eticketing.app.account.AccountType;
import com.eticketing.app.account.AccountTypeRepository;
import com.eticketing.app.analytics.AnalyticsDtos.AnalyticsScope;
import com.eticketing.app.user.RoleEnum;
import com.eticketing.app.user.UserType;
import com.eticketing.app.user.UserTypeRepository;
import com.eticketing.app.web.error.ApiExceptions.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Resolves the multi-tenant analytics scope from the authenticated principal
 * and request headers/params, enforcing strict role-based isolation.
 */
@Component
@RequiredArgsConstructor
public class AnalyticsScopeResolver {

    private final UserTypeRepository userRepository;
    private final AccountTypeRepository accountRepository;

    public AnalyticsScope resolve(
            User principal,
            HttpServletRequest request,
            String requestedCompanyId,
            String requestedPosId) {

        if (principal == null || StringUtils.isBlank(principal.getUsername())) {
            throw new ForbiddenException("Authentication required for analytics");
        }

        String userId = principal.getUsername();
        UserType user = userRepository.findById(userId)
                .orElseThrow(() -> new ForbiddenException("Authenticated user not found"));

        RoleEnum role = user.getRole();
        String headerCompanyId = request != null ? StringUtils.trimToNull(request.getHeader("X-Company-Id")) : null;
        String headerPosId = request != null ? StringUtils.trimToNull(request.getHeader("X-Pos-Id")) : null;
        String paramCompanyId = StringUtils.trimToNull(requestedCompanyId);
        String paramPosId = StringUtils.trimToNull(requestedPosId);

        if (role == RoleEnum.ADMIN) {
            String companyId = paramCompanyId != null ? paramCompanyId : headerCompanyId;
            String posId = paramPosId != null ? paramPosId : headerPosId;
            return new AnalyticsScope(companyId, posId, companyId == null && posId == null);
        }

        if (role == RoleEnum.COMPANY_ADMIN || role == RoleEnum.MANAGER) {
            String companyId = resolveUserCompanyId(user, userId, headerCompanyId);
            if (companyId == null) {
                throw new ForbiddenException("No company scope assigned to this account");
            }
            String posId = paramPosId != null ? paramPosId : headerPosId;
            return new AnalyticsScope(companyId, posId, false);
        }

        if (role == RoleEnum.POS_AGENT) {
            String companyId = resolveUserCompanyId(user, userId, headerCompanyId);
            String posId = user.getTarget() != null ? StringUtils.trimToNull(user.getTarget().getPos()) : null;
            if (posId == null) {
                posId = headerPosId;
            }
            if (companyId == null && posId == null) {
                throw new ForbiddenException("No POS scope assigned to this account");
            }
            return new AnalyticsScope(companyId, posId, false);
        }

        throw new ForbiddenException("Access to analytics is restricted to back-office staff");
    }

    private String resolveUserCompanyId(UserType user, String userId, String headerCompanyId) {
        if (user.getTarget() != null && StringUtils.isNotBlank(user.getTarget().getCompany())) {
            return user.getTarget().getCompany().trim();
        }
        List<AccountType> accounts = accountRepository.findByUserId(userId);
        if (accounts != null && !accounts.isEmpty()) {
            // If header matches one of the user's accounts, prefer it
            if (headerCompanyId != null) {
                for (AccountType acc : accounts) {
                    String accCompanyId = extractCompanyId(acc);
                    if (headerCompanyId.equals(accCompanyId)) {
                        return accCompanyId;
                    }
                }
            }
            return extractCompanyId(accounts.get(0));
        }
        return null;
    }

    private String extractCompanyId(AccountType account) {
        if (account != null && account.getTarget() != null && account.getTarget().getCompany() != null) {
            return StringUtils.trimToNull(account.getTarget().getCompany().getId());
        }
        return null;
    }
}
