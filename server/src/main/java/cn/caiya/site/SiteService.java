package cn.caiya.site;

import cn.caiya.common.*;
import cn.caiya.media.MediaMapper;
import cn.caiya.site.SiteSettings.Appearance;
import cn.caiya.system.AuditService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SiteService {
  private final SiteMapper mapper;
  private final MediaMapper media;
  private final AuditService audit;
  private final ObjectMapper json;

  public SiteService(SiteMapper mapper, MediaMapper media, AuditService audit, ObjectMapper json) {
    this.mapper = mapper;
    this.media = media;
    this.audit = audit;
    this.json = json;
  }

  public Map<String, Object> read() {
    var row = mapper.read();
    try {
      SiteSettings settings = json.readValue(row.get("settings").toString(), SiteSettings.class);
      // Old rows remain untouched until an administrator explicitly saves the settings.
      Appearance theme = settings.appearance();
      if (theme == null) theme = Appearance.DEFAULT.withLegacyBanner(settings.background());
      return Map.of("settings", settings.withAppearance(theme), "lockVersion", row.get("lock_version"));
    } catch (JacksonException e) {
      throw new IllegalStateException("Invalid site settings schema", e);
    }
  }

  private SiteSettings normalizeForSave(SiteSettings settings) {
    Appearance requested = settings.appearance();
    String legacy = settings.background();
    if (requested != null && (legacy == null || legacy.equals(requested.legacyBackground())))
      return settings.withAppearance(requested);

    // Older clients either omit appearance or echo it unchanged while editing background.
    // Keep their banner edit without resetting color/mode. Explicit new edits take priority.
    var current = (SiteSettings) read().get("settings");
    if (requested == null || requested.equals(current.appearance()))
      requested = current.appearance().withLegacyBanner(legacy);
    return settings.withAppearance(requested);
  }

  @Transactional
  public Map<String, Object> save(SiteSettings settings, long version) {
    SafeUrls.check(settings.github());
    if (new HashSet<>(settings.homeModules()).size() != settings.homeModules().size())
      throw new ApiException(400, "首页栏目不能重复");
    if (settings.backgroundAssetId() != null && media.lock(settings.backgroundAssetId()) == null)
      throw new ApiException(400, "背景图片不存在");
    if (settings.avatarAssetId() != null && media.lock(settings.avatarAssetId()) == null)
      throw new ApiException(400, "头像图片不存在");
    if (settings.loginBackgroundAssetId() != null
        && media.lock(settings.loginBackgroundAssetId()) == null)
      throw new ApiException(400, "登录页壁纸不存在");
    if (settings.defaultCoverAssetId() != null
        && media.lock(settings.defaultCoverAssetId()) == null)
      throw new ApiException(400, "默认封面图片不存在");
    SiteSettings normalized = normalizeForSave(settings);
    try {
      if (mapper.save(json.writeValueAsString(normalized), version) != 1)
        throw ApiException.conflict();
    } catch (JacksonException e) {
      throw new ApiException(400, "配置格式无效");
    }
    audit.record("site.update", "site", 0);
    return Map.of("settings", normalized, "lockVersion", version + 1);
  }
}
