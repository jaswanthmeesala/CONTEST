package com.cartpool.notification;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

@Component
@ConditionalOnProperty(name="cartpool.mail.enabled",havingValue="true")
class PoolMailer {
    private final JdbcTemplate db;
    private final PoolNotifications notices;
    private final JavaMailSender mail;
    private final String from;

    PoolMailer(JdbcTemplate db,PoolNotifications notices,JavaMailSender mail,
               @Value("${cartpool.mail.from}") String from) {
        this.db=db;
        this.notices=notices;
        this.mail=mail;
        this.from=from;
    }

    private record Job(UUID pool,UUID user,int attempt) {}

    // Commit the lease before talking to SMTP, so no database lock waits on the network.
    @Scheduled(fixedDelay=2000)
    void drain() {
        for (int i=0;i<20;i++) {
            var jobs=db.query("""
                WITH pick AS (
                    SELECT pool_id,user_id FROM pool_notification
                    WHERE state IN ('QUEUED','SENDING') AND retry_at<=now()
                    ORDER BY retry_at LIMIT 1 FOR UPDATE SKIP LOCKED
                )
                UPDATE pool_notification n SET state='SENDING',attempts=attempts+1,
                    retry_at=now()+interval '2 minutes'
                FROM pick WHERE n.pool_id=pick.pool_id AND n.user_id=pick.user_id
                RETURNING n.pool_id,n.user_id,n.attempts
                """,(rs,row)->new Job(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getInt(3)));
            if(jobs.isEmpty()) return;
            deliver(jobs.getFirst());
        }
    }

    private void deliver(Job job) {
        String state;
        try {
            var notice=notices.find(job.user,job.pool);
            if(notice.isEmpty()) state="EXPIRED";
            else {
                var n=notice.get();
                String to=db.queryForObject("SELECT email FROM account WHERE user_id=?",String.class,job.user);
                var message=mail.createMimeMessage();
                var helper=new MimeMessageHelper(message,true,"UTF-8");
                helper.setValidateAddresses(true);
                helper.setFrom(from);
                helper.setTo(to);
                helper.setSubject(n.subject());
                helper.setText(n.text(),n.html());
                mail.send(message);
                state="SENT";
            }
        } catch (Exception failure) {
            LoggerFactory.getLogger(PoolMailer.class).warn("Pool email attempt {} failed ({})",
                    job.attempt,failure.getClass().getSimpleName());
            state=job.attempt>=5?"FAILED":"QUEUED";
        }
        db.update("""
                UPDATE pool_notification SET state=?,sent_at=CASE WHEN ?='SENT' THEN now() END,
                    retry_at=now()+interval '10 seconds'*power(2,attempts-1)
                WHERE pool_id=? AND user_id=? AND attempts=? AND state='SENDING'
                """,state,state,job.pool,job.user,job.attempt);
    }
}
