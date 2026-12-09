package com.teample.service;

import com.teample.dto.MinutesResponse;
import com.teample.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.function.Supplier;

@Service @RequiredArgsConstructor
public class MeteredMinutesService {
    private final AiUsageService usage;
    private final MinutesService minutes;
    private final PlanService plans;
    public MinutesResponse generate(String project, String fingerprint, String requestKey, AuthenticatedUser user, boolean admin, Supplier<MinutesResponse> action) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (fingerprint.length() > 210000) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        String id = RuntimeLock.hash(user.authUserId() + "\n" + project + "\n" + fingerprint);
        String key = requestKey == null ? null : RuntimeLock.hash(user.authUserId() + ":" + project + ":" + requestKey);
        // Conservative byte bound includes prompt/schema overhead. Provider retries are disabled.
        var row = usage.reserve(id, user.authUserId(), project, key, "MINUTES", 1000000, 0, plans.resolve(user, admin).premium());
        if ("DONE".equals(row.getStatus()) && row.getResultId() != null)
            return minutes.findByProjectIdAndId(project, row.getResultId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.GONE, "이미 생성한 결과가 삭제되었습니다."));
        if (!usage.claim(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리 중이거나 결과 확인이 필요한 AI 요청입니다.");
        AiUsageContext.set((input, output) -> usage.tokens(id, input, output));
        try {
            MinutesResponse result = action.get(); usage.finish(id, result.getId(), true); return result;
        } catch (RuntimeException e) { usage.finish(id, null, false); throw e; }
        finally { AiUsageContext.clear(); }
    }
}
