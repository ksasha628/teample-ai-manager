package com.teample.service;

import com.teample.entity.*;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Service @RequiredArgsConstructor
public class AiUsageService {
    @PersistenceContext private EntityManager em;
    private final RuntimeLock lock;
    private final ServiceEvents events;
    @Value("${app.ai.free-monthly-count:-1}") private long freeCount;
    @Value("${app.ai.premium-monthly-count:-1}") private long premiumCount;
    @Value("${app.ai.monthly-budget-micros:0}") private long budget;
    @Value("${app.ai.input-micros-per-token:0}") private long inputRate;
    @Value("${app.ai.output-micros-per-token:0}") private long outputRate;
    @Value("${app.ai.stt-micros-per-minute:0}") private long sttRate;
    @Value("${app.plan.premium-monthly-minutes:-1}") private long sttMinutes;

    public AiUsage reserve(String id, String user, String project, String key, String kind, long inputBound, long durationMs, boolean premium) {
        if (budget <= 0 || freeCount < 0 || premiumCount < 0 || (kind.equals("STT") && sttMinutes <= 0)
                || (kind.equals("MINUTES") ? inputRate <= 0 || outputRate <= 0 : sttRate <= 0))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI 비용 한도가 아직 설정되지 않았습니다.");
        AiUsage reserved = lock.run(() -> {
            var existing = em.find(AiUsage.class, id);
            if (existing != null) return existing;
            if (key != null && em.createQuery("select count(u) from AiUsage u where u.requestKey = :key", Long.class).setParameter("key", key).getSingleResult() > 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 요청 키에 다른 입력을 사용할 수 없습니다.");
            LocalDateTime month = AppClock.today().withDayOfMonth(1).atStartOfDay();
            long count = em.createQuery("select count(u) from AiUsage u where u.userId=:user and u.kind=:kind and u.createdAt>=:month", Long.class)
                    .setParameter("user", user).setParameter("kind", kind).setParameter("month", month).getSingleResult();
            if (kind.equals("MINUTES") && count >= (premium ? premiumCount : freeCount))
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "이번 달 AI 회의록 생성 한도를 사용했습니다.");
            if (kind.equals("STT") && (durationMs <= 0 || transcriptionMs(user) + durationMs > sttMinutes * 60000))
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "전사 길이를 확인할 수 없거나 월 전사 한도를 초과합니다.");
            long cost = kind.equals("MINUTES") ? Math.addExact(Math.multiplyExact(inputBound, inputRate), Math.multiplyExact(8192, outputRate))
                    : Math.multiplyExact((durationMs + 59999) / 60000, sttRate);
            long used = em.createQuery("select coalesce(sum(u.reservedMicros),0) from AiUsage u where u.createdAt>=:month", Long.class).setParameter("month", month).getSingleResult();
            if (cost > budget - used) return null;
            var row = new AiUsage(); row.setId(id); row.setUserId(user); row.setProjectId(project); row.setRequestKey(key);
            row.setKind(kind); row.setStatus("RUNNING"); row.setInputFingerprint(id); row.setDurationMs(durationMs); row.setReservedMicros(cost); row.setCreatedAt(AppClock.now());
            em.persist(row); return row;
        });
        if (reserved == null) {
            events.emit("budget:" + AppClock.today().withDayOfMonth(1), null, "AI_BUDGET", "AI 월 예산 상한으로 요청을 차단했습니다.");
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "서비스 AI 사용 한도에 도달했습니다. 잠시 후 이용해 주세요.");
        }
        return reserved;
    }
    public boolean claim(String id) {
        return lock.run("ai:" + id, () -> {
            var row = em.find(AiUsage.class, id);
            if (row == null || !"RUNNING".equals(row.getStatus())) return false;
            row.setStatus("SUBMITTED"); return true;
        });
    }
    public void tokens(String id, long input, long output) {
        lock.run("ai:" + id, () -> {
            var row = em.find(AiUsage.class, id); if (row == null) return null;
            row.setInputTokens(input); row.setOutputTokens(output);
            long actual = Math.addExact(Math.multiplyExact(input, inputRate), Math.multiplyExact(output, outputRate));
            row.setCostMicros(actual); row.setReservedMicros(actual); return null;
        });
    }
    public void finish(String id, String result, boolean success) {
        lock.run("ai:" + id, () -> { var row = em.find(AiUsage.class, id); if (row != null) {
            row.setStatus(success ? "DONE" : "UNKNOWN"); row.setResultId(result);
            if (success && "STT".equals(row.getKind())) row.setCostMicros(row.getReservedMicros());
        } return null; });
        if (!success) events.emit("ai-failed:" + id, null, "AI_FAILED", "AI 처리 결과 확인이 필요합니다. 작업 ID: " + id);
    }
    public void providerJob(String id, String job) {
        lock.run("ai:" + id, () -> { var row = em.find(AiUsage.class, id); row.setResultId(job); return null; });
    }
    @Transactional(readOnly=true) public long transcriptionMs(String user) {
        return em.createQuery("select coalesce(sum(u.durationMs),0) from AiUsage u where u.userId=:user and u.kind='STT' and u.createdAt>=:month", Long.class)
                .setParameter("user", user).setParameter("month", AppClock.today().withDayOfMonth(1).atStartOfDay()).getSingleResult();
    }
    @Transactional(readOnly=true) public List<AiUsage> list(String user) {
        var query = em.createQuery("select u from AiUsage u" + (user == null ? "" : " where u.userId=:user") + " order by u.createdAt desc", AiUsage.class);
        if (user != null) query.setParameter("user", user);
        return query.setMaxResults(200).getResultList();
    }
}
