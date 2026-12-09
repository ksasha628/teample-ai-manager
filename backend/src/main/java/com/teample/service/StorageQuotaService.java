package com.teample.service;
import com.teample.entity.StorageReservation;
import com.teample.service.transcription.MediaStorageService;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.Files;
import java.util.UUID;
@Service @RequiredArgsConstructor
public class StorageQuotaService {
    @PersistenceContext private EntityManager em;
    private final RuntimeLock lock;
    private final MediaStorageService media;
    @Value("${app.media.user-quota-bytes:-1}") private long userLimit;
    @Value("${app.media.total-quota-bytes:-1}") private long totalLimit;
    public String reserve(String user,long bytes) {
        return lock.run(() -> {
            if (userLimit <= 0 || totalLimit <= 0)
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Upload quota limits are not configured.");
            long used=em.createQuery("select coalesce(sum(s.bytes),0) from StorageReservation s where s.userId=:user",Long.class).setParameter("user",user).getSingleResult();
            long total=em.createQuery("select coalesce(sum(s.bytes),0) from StorageReservation s",Long.class).getSingleResult();
            if(bytes<=0 || bytes>userLimit-used || bytes>totalLimit-total) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"저장 용량 한도를 초과합니다.");
            try {
                Files.createDirectories(media.baseDir());
                if(Files.getFileStore(media.baseDir()).getUsableSpace() < bytes + 1073741824L) throw new ResponseStatusException(HttpStatus.INSUFFICIENT_STORAGE,"서버 저장 공간이 부족합니다.");
            } catch(java.io.IOException e) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"저장 공간을 확인하지 못했습니다."); }
            var row=new StorageReservation(); row.setId(UUID.randomUUID().toString()); row.setUserId(user); row.setBytes(bytes); em.persist(row); return row.getId();
        });
    }
    public void attach(String id,String path) { lock.run("storage:" + id, () -> { var row=em.find(StorageReservation.class,id); row.setPath(path); return null; }); }
    public void release(String id) { lock.run("storage:" + id, () -> { var row=em.find(StorageReservation.class,id); if(row!=null) em.remove(row); return null; }); }
}
