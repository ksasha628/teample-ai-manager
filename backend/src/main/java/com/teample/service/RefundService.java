package com.teample.service;
import com.teample.entity.*;
import com.teample.repository.PaymentRecordRepository;
import com.teample.service.payment.TossPaymentsClient;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
@Service @RequiredArgsConstructor
public class RefundService {
    @PersistenceContext private EntityManager em;
    private final RuntimeLock lock;
    private final TossPaymentsClient toss;
    private final PaymentRecordRepository payments;
    private final PlanService plans;
    private final OperationsService operations;
    private final ServiceEvents events;
    public RefundRecord refund(String paymentId, String actor, String reason) {
        var payment = payments.findById(paymentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        RefundRecord refund = lock.run("refund:" + RuntimeLock.hash(paymentId), () -> {
            String id=RuntimeLock.hash("refund:"+paymentId);
            var row=em.find(RefundRecord.class,id);
            if(row!=null) return row;
            if(!"DONE".equals(payment.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT,"승인 완료된 결제만 환불할 수 있습니다.");
            row=new RefundRecord(); row.setId(id); row.setPaymentId(paymentId); row.setUserId(payment.getUserId()); row.setActor(actor);
            row.setReason(reason); row.setAmount(payment.getAmount()); row.setStatus("PENDING"); em.persist(row);
            operations.audit(actor,"REFUND",paymentId,"REQUESTED",reason); return row;
        });
        if("DONE".equals(refund.getStatus())) return refund;
        try {
            // Query first after any interruption. A stable cancellation key prevents duplicate refunds.
            var remote=toss.findByOrderId(payment.getOrderId()); verify(payment,remote);
            if("DONE".equals(remote.status())) remote=toss.cancel(remote.paymentKey(),refund.getReason(),refund.getId());
            verify(payment,remote);
            if(!"CANCELED".equals(remote.status())) throw new ResponseStatusException(HttpStatus.CONFLICT,"전액 취소 상태를 확인하지 못했습니다.");
            applyCancellation(payment.getId(),actor);
            return lock.run("refund:" + refund.getId(), () -> { var row=em.find(RefundRecord.class,refund.getId()); row.setStatus("DONE"); row.setCompletedAt(AppClock.now()); return row; });
        } catch(TossPaymentsClient.TossPaymentsException e) {
            operations.audit(actor,"REFUND",paymentId,"PENDING_RECONCILIATION");
            events.emit("refund-error:"+refund.getId(),null,"REFUND_PENDING","환불 결과 확인이 필요합니다: "+refund.getId());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"환불 결과 확인 중입니다. 같은 요청으로 재조회할 수 있습니다.");
        } catch(RuntimeException e) {
            operations.audit(actor,"REFUND",paymentId,"PENDING_RECONCILIATION",reason);
            events.emit("refund-error:"+refund.getId(),null,"REFUND_PENDING","Refund outcome requires operator reconciliation: "+refund.getId());
            throw e;
        }
    }
    public void applyCancellation(String paymentId,String actor) {
        String user=lock.run("payment:" + paymentId, () -> {
            var payment=em.find(PaymentRecord.class,paymentId,LockModeType.PESSIMISTIC_WRITE);
            if("CANCELED".equals(payment.getStatus())) return payment.getUserId();
            payment.setStatus("CANCELED");
            var sub=em.find(Subscription.class,payment.getSubscriptionId(),LockModeType.PESSIMISTIC_WRITE);
            // An old refunded period must not revoke a newer paid period.
            if(sub!=null && payment.getPeriodStart()!=null && payment.getPeriodStart().equals(sub.getCurrentPeriodStart())) {
                sub.setStatus(SubscriptionStatus.CANCELED); sub.setCanceledAt(AppClock.now()); sub.setNextBillingAt(null);
                sub.setCurrentPeriodEnd(AppClock.now()); plans.shortenSubscriptionGrant(payment.getUserId(),AppClock.now(),"결제 환불");
            }
            operations.audit(actor,"PAYMENT_CANCELED",paymentId,"DONE"); return payment.getUserId();
        });
        events.emit("refund-done:"+paymentId,user,"REFUND","결제 환불이 완료되었습니다.");
    }
    public static void verify(PaymentRecord stored,TossPaymentsClient.Payment remote) {
        if(remote==null || !stored.getOrderId().equals(remote.orderId()) || stored.getAmount()!=remote.totalAmount()
                || (stored.getPaymentKey()!=null && !stored.getPaymentKey().equals(remote.paymentKey())))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"결제 조회 정보가 일치하지 않습니다.");
    }
    public List<RefundRecord> list(String user) {
        return lock.run("refund-list:" + (user == null ? "admin" : RuntimeLock.hash(user)), () -> {
            var query=em.createQuery("select r from RefundRecord r"+(user==null?"":" where r.userId=:user")+" order by r.createdAt desc",RefundRecord.class);
            if(user!=null) query.setParameter("user",user); return query.setMaxResults(200).getResultList();
        });
    }
}
