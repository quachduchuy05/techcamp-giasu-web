package techcamp.giasu.controller;

import java.security.Principal;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import techcamp.giasu.model.Account;
import techcamp.giasu.model.PushDevice;
import techcamp.giasu.repo.Repos.PushDevices;
import techcamp.giasu.service.Core;
import techcamp.giasu.service.PushService;

@Controller
@RequestMapping("/push")
@Transactional
public class PushController {
    private final PushDevices devices;
    private final PushService push;
    private final Core core;

    public PushController(PushDevices devices, PushService push, Core core) {
        this.devices = devices; this.push = push; this.core = core;
    }

    @GetMapping("/khoa")
    @ResponseBody
    Map<String, String> key() { return Map.of("key", push.publicKey()); }

    /** Một trình duyệt chỉ thuộc về tài khoản đăng nhập gần nhất. */
    @PostMapping("/dang-ky")
    ResponseEntity<Void> subscribe(Principal principal, @RequestParam String endpoint, @RequestParam String p256dh,
                                   @RequestParam String auth) {
        if (endpoint.length() > 1000 || !push.allowed(endpoint) || !PushService.validKeys(p256dh, auth))
            return ResponseEntity.badRequest().build();
        Account me = core.me(principal);
        devices.deleteByEndpoint(endpoint);
        var mine = devices.findByAccount(me);
        if (mine.size() >= 10) devices.delete(mine.getFirst());
        PushDevice d = new PushDevice();
        d.setAccount(me); d.setEndpoint(endpoint); d.setP256dh(p256dh); d.setAuth(auth);
        devices.save(d);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/huy")
    ResponseEntity<Void> unsubscribe(Principal principal, @RequestParam String endpoint) {
        Account me = core.me(principal);
        devices.findByAccount(me).stream().filter(d -> d.getEndpoint().equals(endpoint)).forEach(devices::delete);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/thu")
    ResponseEntity<Void> test(Principal principal) {
        push.send(core.me(principal), "Thông báo thử: thiết bị này đã nhận được.", "/thong-bao");
        return ResponseEntity.noContent().build();
    }
}
