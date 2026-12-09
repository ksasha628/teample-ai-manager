package com.teample.service;
import com.teample.entity.SupportTicket;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
@Service @RequiredArgsConstructor
public class SupportService {
    @PersistenceContext private EntityManager em;
    private final OperationsService operations;
    @Transactional public SupportTicket create(String user, String category, String subject, String message) {
        if (!Set.of("ERROR","PRIVACY","PAYMENT","OTHER").contains(category)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var ticket=new SupportTicket(); ticket.setUserId(user); ticket.setCategory(category); ticket.setSubject(subject); ticket.setMessage(message); em.persist(ticket); return ticket;
    }
    @Transactional(readOnly=true) public List<SupportTicket> list(String user) {
        var query=em.createQuery("select t from SupportTicket t"+(user==null?"":" where t.userId=:user")+" order by t.createdAt desc",SupportTicket.class);
        if(user!=null) query.setParameter("user",user); return query.setMaxResults(200).getResultList();
    }
    @Transactional public SupportTicket update(String id,String actor,String status,String reply) {
        if(!Set.of("OPEN","IN_PROGRESS","RESOLVED","REJECTED").contains(status)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var ticket=em.find(SupportTicket.class,id,LockModeType.PESSIMISTIC_WRITE);
        if(ticket==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        ticket.setAssignedTo(actor); ticket.setStatus(status); ticket.setReply(reply); ticket.setUpdatedAt(AppClock.now());
        operations.audit(actor,"SUPPORT_UPDATE",id,status); return ticket;
    }
    @Transactional public void verifyPrivacyIdentity(String id, String user) {
        var ticket = em.find(SupportTicket.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (ticket == null || !user.equals(ticket.getUserId()) || !"PRIVACY".equals(ticket.getCategory()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        ticket.setIdentityVerifiedAt(AppClock.now());
    }
}
