package com.eticketing.app.ai;

import com.eticketing.app.ai.AiDtos.AiAskRequest;
import com.eticketing.app.ai.AiDtos.AiAskResponse;
import com.eticketing.app.ai.AiDtos.IngestResponse;
import com.eticketing.app.user.UserType;
import com.eticketing.app.user.UserTypeRepository;
import com.eticketing.app.web.error.ApiExceptions.BadRequestException;
import com.eticketing.app.web.error.ApiExceptions.UnauthorizedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
@Tag(name = "AI Assistant (RAG + Gemini)", description = "Multi-tenant RAG endpoints powered by Gemini")
@RequiredArgsConstructor
public class AiController {

    private final RagIngestionService ingestionService;
    private final RagQueryService queryService;
    private final UserTypeRepository userRepository;
    private final HttpServletRequest httpServletRequest;

    @Operation(summary = "Index/refresh company trips, buses, and platform policies for RAG")
    @PostMapping("/ingest")
    public ResponseEntity<IngestResponse> ingest(@AuthenticationPrincipal User principal) {
        String companyId = resolveCompanyId(principal);
        return ResponseEntity.ok(ingestionService.ingestCompanyKnowledge(companyId));
    }

    @Operation(summary = "Ask the multi-tenant Gemini RAG assistant")
    @PostMapping("/ask")
    public ResponseEntity<AiAskResponse> ask(
            @Valid @RequestBody AiAskRequest req,
            @AuthenticationPrincipal User principal) {
        String companyId = resolveCompanyId(principal);
        return ResponseEntity.ok(queryService.ask(req.getQuestion(), companyId));
    }

    private String resolveCompanyId(User principal) {
        if (principal == null) {
            throw new UnauthorizedException("Authentication required");
        }
        String headerCompanyId = httpServletRequest.getHeader("X-Company-Id");
        if (headerCompanyId != null && !headerCompanyId.isBlank()) {
            return headerCompanyId.trim();
        }
        UserType user = userRepository.findById(principal.getUsername())
                .orElseThrow(() -> new UnauthorizedException("User not found"));
        if (user.getTarget() == null || user.getTarget().getCompany() == null) {
            throw new BadRequestException("User has no company assigned");
        }
        return user.getTarget().getCompany();
    }
}
