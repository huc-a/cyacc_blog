package cn.caiya;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.caiya.auth.AuthMapper;
import cn.caiya.media.MediaService;
import cn.caiya.site.SiteService;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "admin", roles = "ADMIN")
@Transactional
class AdminAppearanceIntegrationTest extends DatabaseTestSupport {
  @Autowired SiteService site;
  @Autowired MediaService media;
  @Autowired AuthMapper accounts;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;

  long upload() throws Exception {
    return ((Number)
            media
                .upload(
                    new MockMultipartFile(
                        "file", "custom.gif", "image/gif", GifFixtures.animation(2)))
                .get("id"))
        .longValue();
  }

  long version(Map<String, Object> value) {
    return ((Number) value.get("lockVersion")).longValue();
  }

  String body(Object value) throws Exception {
    return json.writeValueAsString(value);
  }

  private Map<String, Object> settings() {
    return json.convertValue(
        site.read().get("settings"),
        new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
  }

  private ResultActions save(Map<String, Object> settings, long version) throws Exception {
    return mvc.perform(
        put("/api/admin/site")
            .with(csrf())
            .contentType("application/json")
            .content(body(Map.of("settings", settings, "lockVersion", version))));
  }

  @ParameterizedTest
  @CsvSource({"mist,coast", "blue,wallpaper", "dusk,plain"})
  void existingRowsHaveAnAppearanceWithoutBeingRewritten(String background, String banner)
      throws Exception {
    jdbc.update(
        "UPDATE site_setting SET value_jsonb = jsonb_set(value_jsonb - 'appearance',"
            + " '{background}', to_jsonb(?::text)) WHERE setting_key='site.public'",
        background);
    String sql = "SELECT value_jsonb::text, lock_version FROM site_setting WHERE setting_key='site.public'";
    var before = jdbc.queryForMap(sql);
    mvc.perform(get("/api/public/site"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.background").value(background))
        .andExpect(jsonPath("$.appearance.banner").value(banner))
        .andExpect(jsonPath("$.appearance.color").value("sky"))
        .andExpect(jsonPath("$.appearance.mode").value("light"));
    mvc.perform(get("/api/admin/site"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.settings.appearance.banner").value(banner));
    assertThat(jdbc.queryForMap(sql)).isEqualTo(before);
  }

  @Test
  void savingAppearanceRefreshesThePublicRepresentationAndKeepsLegacyClientsWorking()
      throws Exception {
    var first = mvc.perform(get("/api/public/site"))
        .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-cache")))
        .andReturn();
    String etag = first.getResponse().getHeader("ETag");
    assertThat(etag).isNotBlank();
    mvc.perform(get("/api/public/site").header("If-None-Match", etag))
        .andExpect(status().isNotModified());

    long version = version(site.read());
    long backgroundId = upload();
    var values = settings();
    values.put("backgroundAssetId", backgroundId);
    values.put("appearance", Map.of("banner", "plain", "color", "lilac", "mode", "system"));
    save(values, version)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.settings.background").value("dusk"))
        .andExpect(jsonPath("$.lockVersion").value(version + 1));
    save(values, version).andExpect(status().isConflict());
    mvc.perform(get("/api/public/site").header("If-None-Match", etag))
        .andExpect(status().isOk())
        .andExpect(header().string("ETag", org.hamcrest.Matchers.not(etag)))
        .andExpect(jsonPath("$.appearance.banner").value("plain"))
        .andExpect(jsonPath("$.appearance.color").value("lilac"))
        .andExpect(jsonPath("$.appearance.mode").value("system"))
        .andExpect(jsonPath("$.backgroundAssetId").value(backgroundId));

    // A previous admin form echoes the full object and only changes background.
    var legacy = settings();
    legacy.put("background", "blue");
    save(legacy, version + 1)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.settings.appearance.banner").value("wallpaper"));
    legacy.remove("appearance");
    legacy.put("background", "mist");
    legacy.put("author", "作者修改");
    save(legacy, version + 2).andExpect(status().isOk());
    mvc.perform(get("/api/public/site"))
        .andExpect(jsonPath("$.author").value("作者修改"))
        .andExpect(jsonPath("$.appearance.banner").value("coast"))
        .andExpect(jsonPath("$.appearance.color").value("lilac"))
        .andExpect(jsonPath("$.appearance.mode").value("system"))
        .andExpect(jsonPath("$.backgroundAssetId").value(backgroundId));

    var modern = settings();
    modern.remove("background");
    modern.put("appearance", Map.of("banner", "wallpaper", "color", "mint", "mode", "dark"));
    save(modern, version + 3)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.settings.background").value("blue"))
        .andExpect(jsonPath("$.settings.appearance.mode").value("dark"));
  }

  @Test
  void invalidAppearanceCannotOverwriteSavedSettings() throws Exception {
    var original = site.read();
    var values = settings();
    for (var invalid : List.of(
        Map.of("banner", "blue", "color", "mint", "mode", "light"),
        Map.of("banner", "coast", "color", "#fff", "mode", "light"),
        Map.of("banner", "coast", "color", "rose", "mode", "auto"),
        Map.of("color", "amber", "mode", "dark"),
        Map.of("banner", "plain", "color", "sky", "mode", "dark", "unexpected", "value"))) {
      values.put("appearance", invalid);
      save(values, version(original)).andExpect(status().isBadRequest());
    }
    assertThat(site.read()).isEqualTo(original);
  }

  @Test
  void policeRecordAndLoginWallpaperPreservePublicMediaRulesAndSettingsLocks() throws Exception {
    long id = upload();
    var original = site.read();
    var values =
        json.convertValue(
            original.get("settings"),
            new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
    mvc.perform(get("/api/public/media/" + id)).andExpect(status().isNotFound());
    values.put("policeNumber", "桂公网安备45010302001234号");
    values.put("loginBackgroundAssetId", id);
    values.remove("blur");
    var request = Map.of("settings", values, "lockVersion", original.get("lockVersion"));
    mvc.perform(
            put("/api/admin/site")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(request)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/public/site"))
        .andExpect(jsonPath("$.blur").value(0))
        .andExpect(jsonPath("$.policeNumber").value(values.get("policeNumber")))
        .andExpect(jsonPath("$.loginBackgroundAssetId").value(id));
    mvc.perform(get("/api/public/media/" + id))
        .andExpect(status().isOk())
        .andExpect(content().contentType("image/gif"));
    mvc.perform(
            delete("/api/admin/media/" + id)
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()))
        .andExpect(status().isConflict());
    mvc.perform(
            put("/api/admin/site")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(request)))
        .andExpect(status().isConflict());
    for (Object invalid : List.of(-1L, Long.MAX_VALUE)) {
      values.put("loginBackgroundAssetId", invalid);
      mvc.perform(
              put("/api/admin/site")
                  .with(
                      org.springframework.security.test.web.servlet.request
                          .SecurityMockMvcRequestPostProcessors.csrf())
                  .contentType("application/json")
                  .content(body(Map.of("settings", values, "lockVersion", version(site.read())))))
          .andExpect(status().isBadRequest());
    }
    values.put("loginBackgroundAssetId", null);
    values.put("policeNumber", "not-a-record");
    mvc.perform(
            put("/api/admin/site")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(Map.of("settings", values, "lockVersion", version(site.read())))))
        .andExpect(status().isBadRequest());
    values.put("policeNumber", "");
    mvc.perform(
            put("/api/admin/site")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(Map.of("settings", values, "lockVersion", version(site.read())))))
        .andExpect(status().isOk());
    mvc.perform(get("/api/public/media/" + id)).andExpect(status().isNotFound());
    mvc.perform(
            delete("/api/admin/media/" + id)
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()))
        .andExpect(status().isOk());
    mvc.perform(get("/api/admin/media/" + id + "/file")).andExpect(status().isNotFound());
  }

  @Test
  void administratorAvatarIsPrivateReferencedAndProtectedByOptimisticLock() throws Exception {
    long id = upload(), version = ((Number) accounts.find("admin").get("lock_version")).longValue();
    var request =
        new HashMap<String, Object>(
            Map.of("displayName", "头像测试", "avatarAssetId", id, "lockVersion", version));
    mvc.perform(
            put("/api/admin/account/profile")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(request)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/auth/me"))
        .andExpect(jsonPath("$.avatarAssetId").value(id))
        .andExpect(jsonPath("$.displayName").value("头像测试"))
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
    mvc.perform(get("/api/admin/media/" + id + "/file")).andExpect(status().isOk());
    mvc.perform(get("/api/public/media/" + id)).andExpect(status().isNotFound());
    mvc.perform(
            delete("/api/admin/media/" + id)
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()))
        .andExpect(status().isConflict());
    mvc.perform(
            put("/api/admin/account/profile")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(request)))
        .andExpect(status().isConflict());
    request.put("lockVersion", version + 1);
    for (long invalid : List.of(-1L, Long.MAX_VALUE)) {
      request.put("avatarAssetId", invalid);
      mvc.perform(
              put("/api/admin/account/profile")
                  .with(
                      org.springframework.security.test.web.servlet.request
                          .SecurityMockMvcRequestPostProcessors.csrf())
                  .contentType("application/json")
                  .content(body(request)))
          .andExpect(status().isBadRequest());
    }
    request.put("avatarAssetId", null);
    mvc.perform(
            put("/api/admin/account/profile")
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf())
                .contentType("application/json")
                .content(body(request)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/auth/me"))
        .andExpect(jsonPath("$.avatarAssetId").value(org.hamcrest.Matchers.nullValue()));
    mvc.perform(
            delete("/api/admin/media/" + id)
                .with(
                    org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()))
        .andExpect(status().isOk());
    mvc.perform(get("/api/admin/media/" + id + "/file")).andExpect(status().isNotFound());
  }
}
