package com.teample.service;
import com.teample.entity.*;
import com.teample.dto.MinutesResponse;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Service @RequiredArgsConstructor
public class PrivacyRequestService {
    @PersistenceContext private EntityManager em;
    private final MinutesService minutes;
    private final OperationsService operations;
    private final FileDeletionQueue files;
    private final ObjectMapper mapper=new ObjectMapper();
    @Transactional public void redact(String ticketId,String minutesId,String actor,String find,String replacement,boolean deleteRecording) {
        var ticket=em.find(SupportTicket.class,ticketId,LockModeType.PESSIMISTIC_WRITE);
        if(ticket==null || !"PRIVACY".equals(ticket.getCategory()) || ticket.getIdentityVerifiedAt()==null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Server verified identity confirmation is required.");
        var item=em.find(Minutes.class,minutesId,LockModeType.PESSIMISTIC_WRITE);
        if(item==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (em.createQuery("select count(m) from ProjectMember m where m.project.id=:project and m.userId=:user", Long.class)
                .setParameter("project", item.getProject().getId()).setParameter("user", ticket.getUserId()).getSingleResult() == 0)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Requester is not a member of the target project.");
        try {
            MinutesResponse before=minutes.findById(minutesId).orElseThrow();
            JsonNode changed=replace(mapper.valueToTree(before),find,replacement);
            minutes.update(item.getProject().getId(),minutesId,mapper.treeToValue(changed,MinutesResponse.class));
            item.setRawText(item.getRawText()==null?null:item.getRawText().replace(find,replacement));
            item.setEvidence(null);
            if(item.getTranscriptionId()!=null) {
                var transcript=em.find(Transcription.class,item.getTranscriptionId(),LockModeType.PESSIMISTIC_WRITE);
                if(transcript!=null) {
                    if(!transcript.getStatus().isTerminal()) throw new ResponseStatusException(HttpStatus.CONFLICT,"전사 처리 완료 후 정정해 주세요.");
                    if(transcript.getSegmentsJson()!=null) transcript.setSegmentsJson(mapper.writeValueAsString(replace(mapper.readTree(transcript.getSegmentsJson()),find,replacement)));
                    if(transcript.getSpeakerNamesJson()!=null) transcript.setSpeakerNamesJson(mapper.writeValueAsString(replace(mapper.readTree(transcript.getSpeakerNamesJson()),find,replacement)));
                    if(deleteRecording) { files.enqueue(transcript.getStoragePath()); transcript.setStoragePath(null); }
                }
            }
            ticket.setStatus("RESOLVED"); ticket.setAssignedTo(actor); ticket.setUpdatedAt(AppClock.now());
            ticket.setReply("요청한 기록의 개인정보 정정·삭제 처리를 완료했습니다.");
            operations.audit(actor,"PRIVACY_REDACTION",RuntimeLock.hash(ticketId+":"+minutesId),"DONE","Verified privacy request");
        } catch(com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException("Privacy redaction failed",e); }
    }
    private JsonNode replace(JsonNode node,String find,String replacement) {
        if(node.isTextual()) return TextNode.valueOf(node.asText().replace(find,replacement));
        if(node.isArray()) { ArrayNode out=mapper.createArrayNode(); node.forEach(n->out.add(replace(n,find,replacement))); return out; }
        if(node.isObject()) { ObjectNode out=mapper.createObjectNode(); node.fields().forEachRemaining(e->out.set(e.getKey(),e.getKey().equals("id")||e.getKey().endsWith("Id")?e.getValue():replace(e.getValue(),find,replacement))); return out; }
        return node;
    }
    @Transactional public void suspension(String user,String actor,boolean suspended,String reason) {
        var account=em.find(ServiceAccount.class,user,LockModeType.PESSIMISTIC_WRITE);
        if(account==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(!"ACTIVE".equals(account.getStatus())&&!"SUSPENDED".equals(account.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT);
        account.setStatus(suspended?"SUSPENDED":"ACTIVE");
        operations.audit(actor,"ACCOUNT_SUSPENSION",RuntimeLock.hash(user),suspended?"SUSPENDED":"ACTIVE",reason);
    }
}
