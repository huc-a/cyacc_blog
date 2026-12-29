package cn.caiya.site;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class SiteController {
  private final SiteService service;

  public SiteController(SiteService service) {
    this.service = service;
  }

  public record Input(
      @NotNull @Valid SiteSettings settings, @NotNull @PositiveOrZero Long lockVersion) {}

  @GetMapping("/api/public/site")
  public ResponseEntity<SiteSettings> publicSite() {
    var site = service.read();
    // Revalidate settings immediately after a save, independently of article list caching.
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noCache().cachePublic())
        .eTag("W/\"site-v2-" + site.get("lockVersion") + "\"")
        .body((SiteSettings) site.get("settings"));
  }

  @GetMapping("/api/admin/site")
  public Map<String, Object> adminSite() {
    return service.read();
  }

  @PutMapping("/api/admin/site")
  public Map<String, Object> save(@Valid @RequestBody Input input) {
    return service.save(input.settings(), input.lockVersion());
  }
}
