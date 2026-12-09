package com.teample.security;
import com.teample.service.ServiceEvents;
import com.teample.service.AppClock;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
@Component @Order(Ordered.HIGHEST_PRECEDENCE + 8) @RequiredArgsConstructor
public class FailureAlertFilter extends OncePerRequestFilter {
    private final ServiceEvents events;
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        boolean failed=false;
        try { chain.doFilter(request,response); }
        catch(ServletException|IOException|RuntimeException e) { failed=true; throw e; }
        finally {
            if(failed||response.getStatus()>=500) {
                try { events.emit("http-failure:"+AppClock.now().withSecond(0).withNano(0),null,"SERVER_ERROR","서버 API 처리 실패가 발생했습니다. 서버 로그와 상태를 확인해 주세요."); }
                catch(RuntimeException ignored) { org.slf4j.LoggerFactory.getLogger(getClass()).error("Operator alert persistence failed"); }
            }
        }
    }
}
