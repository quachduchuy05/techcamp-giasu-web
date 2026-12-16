package techcamp.giasu.service;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techcamp.giasu.model.Account;
import techcamp.giasu.model.BroadcastLog;
import techcamp.giasu.model.Types.Role;
import techcamp.giasu.repo.Repos.*;

/** Gửi thông báo hàng loạt, kể cả thông báo hẹn giờ. */
@Service
public class BroadcastJob {
    private final Accounts accounts;
    private final Broadcasts broadcasts;
    private final Core core;

    public BroadcastJob(Accounts accounts, Broadcasts broadcasts, Core core) {
        this.accounts = accounts; this.broadcasts = broadcasts; this.core = core;
    }

    public List<Account> audience(String group) {
        return accounts.findAll().stream()
                .filter(a -> a.getRole() != Role.ADMIN && !a.isLocked() && ("ALL".equals(group) || a.getRole().name().equals(group))).toList();
    }

    /** Gửi cho từng người trong nhóm và đánh dấu đã gửi. */
    public void deliver(BroadcastLog log) {
        var to = audience(log.getAudience());
        String head = log.getTitle() == null || log.getTitle().isBlank() ? "" : log.getTitle() + ": ";
        to.forEach(a -> core.notify(a, head + log.getContent(), null));
        log.setRecipients(to.size());
        log.setSent(true);
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    @Transactional
    public void sendDue() {
        for (BroadcastLog l : broadcasts.findBySentFalseAndScheduledAtBefore(LocalDateTime.now())) deliver(l);
    }
}
