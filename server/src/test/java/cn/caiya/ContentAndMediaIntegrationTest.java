package cn.caiya;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.caiya.common.*;
import cn.caiya.content.*;
import cn.caiya.media.*;
import cn.caiya.site.*;
import tools.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser(username = "admin", roles = "ADMIN")
class ContentAndMediaIntegrationTest extends DatabaseTestSupport {
  @Autowired ContentService contents;
  @Autowired ContentMapper contentMapper;
  @Autowired DetailMapper detailMapper;
  @Autowired MediaService media;
  @Autowired MediaMapper mediaMapper;
  @Autowired TaxonomyMapper taxonomy;
  @Autowired SiteService site;
  @Autowired ObjectMapper json;
  @Autowired MockMvc mvc;
  @Autowired JdbcTemplate jdbc;

  @Test
  void contentPaginationBoundsDerivedOffsetForAdminAndPublicLists() {
    var maxOffsetPageSize10 =
        new ContentQuery(false, "", "all", "", null, null, null, false, 1_001, 10);
    assertThat(contents.list(maxOffsetPageSize10))
        .containsEntry("page", 1_001)
        .containsEntry("size", 10);
    assertThat(contents.publicList(maxOffsetPageSize10).page()).isEqualTo(1_001);

    var maxOffsetPageSize50 =
        new ContentQuery(false, "", "all", "", null, null, null, false, 201, 50);
    assertThat(contents.list(maxOffsetPageSize50))
        .containsEntry("page", 201)
        .containsEntry("size", 50);
    assertThat(contents.publicList(maxOffsetPageSize50).page()).isEqualTo(201);

    var tooDeepSize10 =
        new ContentQuery(false, "", "all", "", null, null, null, false, 1_002, 10);
    assertThatThrownBy(() -> contents.list(tooDeepSize10)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> contents.publicList(tooDeepSize10)).isInstanceOf(ApiException.class);

    var tooDeepSize50 =
        new ContentQuery(false, "", "all", "", null, null, null, false, 202, 50);
    assertThatThrownBy(() -> contents.list(tooDeepSize50)).isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> contents.publicList(tooDeepSize50)).isInstanceOf(ApiException.class);
  }

  String slug() {
    return "test-" + UUID.randomUUID();
  }

  long n(Map<String, Object> row, String key) {
    return ((Number) row.get(key)).longValue();
  }

  ContentInput input(String type, String slug, String title, long version) {
    return new ContentInput(
        type,
        slug,
        title,
        "摘要 " + title,
        "# 正文 " + title,
        version,
        null,
        List.of(),
        null,
        null,
        List.of());
  }

  private static final java.util.concurrent.atomic.AtomicInteger PNG_VARIANT =
      new java.util.concurrent.atomic.AtomicInteger();

  byte[] png() throws IOException {
    // Each upload must be a distinct image: identical bytes are now
    // deduplicated by sha256 into a single shared asset.
    var image = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
    image.setRGB(0, 0, PNG_VARIANT.incrementAndGet());
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    return output.toByteArray();
  }

  long upload() throws IOException {
    return n(media.upload(new MockMultipartFile("file", "test.png", "image/png", png())), "id");
  }

  @Test
  void articleCategoriesAreReturnedFilteredAndProtectedWhileReferenced() throws Exception {
    String slug = slug(), categorySlug = "category-" + slug;
    var category = new HashMap<String, Object>();
    category.put("name", "Category " + slug);
    category.put("slug", categorySlug);
    category.put("sortOrder", 10);
    taxonomy.createCategory(category);
    long categoryId = n(category, "id");
    var input =
        new ContentInput(
            "article",
            slug,
            "Categorized article",
            "Summary",
            "Body",
            0L,
            null,
            List.of(),
            categoryId,
            null,
            List.of());
    var draft = contents.create(input);
    long contentId = n(draft, "id");
    var saved = contents.save(contentId, input);
    var published = contents.publish(contentId, n(saved, "lockVersion"));
    assertThat(published.get("categoryId")).isEqualTo(categoryId);
    assertThat(
            contents
                .list(
                    new ContentQuery(
                        true, "article", "all", "", null, categoryId, null, false, 1, 10))
                .get("total"))
        .isEqualTo(1L);
    mvc.perform(get("/api/public/taxonomy"))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.categories[?(@.id == " + categoryId + ")].name").value("Category " + slug));
    mvc.perform(
            get("/api/public/contents")
                .param("type", "article")
                .param("categoryId", Long.toString(categoryId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].categoryName").value("Category " + slug));
    mvc.perform(get("/api/public/contents/" + slug))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.categoryName").value("Category " + slug))
        .andExpect(jsonPath("$.categoryId").value(categoryId));
    assertThat(contents.publicDetail(slug).categoryName()).isEqualTo("Category " + slug);
    assertThat(taxonomy.categoryReferences(categoryId)).isPositive();
    mvc.perform(delete("/api/admin/taxonomy/categories/" + categoryId).with(csrf()))
        .andExpect(status().isConflict());
  }

  @Test
  @org.springframework.transaction.annotation.Transactional
  void readingNeighborsUsePublicTitlesAndStableOrderWithinTheSameType() throws Exception {
    // Isolate the visible article sequence inside this rolled-back test transaction.
    jdbc.update(
        "UPDATE content SET publish_status='offline' WHERE content_type='article' AND"
            + " publish_status='published'");
    var sequence = new ArrayList<Map<String, Object>>();
    for (int i = 0; i < 7; i++) {
      String type = "article";
      var item = contents.create(input(type, slug(), "公开标题 " + i, 0));
      if (i != 1) item = contents.publish(n(item, "id"), n(item, "lockVersion"));
      jdbc.update(
          "UPDATE content SET last_published_at='2099-01-01T00:00:00Z' WHERE id=?", n(item, "id"));
      sequence.add(item);
    }
    var previous = sequence.get(0);
    var current = sequence.get(2);
    var next = sequence.get(6);
    contents.transition(n(sequence.get(3), "id"), n(sequence.get(3), "lockVersion"), "offline");
    contents.transition(n(sequence.get(4), "id"), n(sequence.get(4), "lockVersion"), "offline");
    contents.transition(n(sequence.get(5), "id"), n(sequence.get(5), "lockVersion"), "trash");
    previous =
        contents.save(
            n(previous, "id"),
            input(
                "article",
                previous.get("slug").toString(),
                "尚未发布的标题",
                n(previous, "lockVersion")));
    String path = "/api/public/contents/" + current.get("slug");
    mvc.perform(get(path))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.navigation.previous.slug").value(previous.get("slug")))
        .andExpect(jsonPath("$.navigation.previous.title").value("公开标题 0"))
        .andExpect(jsonPath("$.navigation.next.slug").value(next.get("slug")))
        .andExpect(jsonPath("$.navigation.next.contentType").value("article"))
        .andExpect(jsonPath("$.navigation.previous.lockVersion").doesNotExist());
    mvc.perform(get("/api/public/contents/" + previous.get("slug")))
        .andExpect(jsonPath("$.navigation.previous").value(org.hamcrest.Matchers.nullValue()));
    mvc.perform(get("/api/public/contents/" + next.get("slug")))
        .andExpect(jsonPath("$.navigation.next").value(org.hamcrest.Matchers.nullValue()));
    contents.transition(n(previous, "id"), n(previous, "lockVersion"), "offline");
    contents.transition(n(next, "id"), n(next, "lockVersion"), "trash");
    mvc.perform(get(path))
        .andExpect(jsonPath("$.navigation.previous").value(org.hamcrest.Matchers.nullValue()))
        .andExpect(jsonPath("$.navigation.next").value(org.hamcrest.Matchers.nullValue()));
    contents.transition(n(current, "id"), n(current, "lockVersion"), "offline");
    for (var item : List.of(current, sequence.get(1), sequence.get(5)))
      mvc.perform(get("/api/public/contents/" + item.get("slug"))).andExpect(status().isNotFound());
  }

  @Test
  @SuppressWarnings("unchecked")
  void listTagsFollowPublishedRevisionWithoutLeakingWorkingTags() {
    String slug = slug();
    var oldTag =
        new HashMap<String, Object>(
            Map.of("name", "published-" + slug, "slug", "published-" + slug));
    taxonomy.createTag(oldTag);
    var nextTag =
        new HashMap<String, Object>(Map.of("name", "working-" + slug, "slug", "working-" + slug));
    taxonomy.createTag(nextTag);
    var input =
        new ContentInput(
            "article",
            slug,
            slug,
            "摘要",
            "正文",
            0L,
            null,
            List.of(n(oldTag, "id")),
            null,
            null,
            List.of());
    var item = contents.create(input);
    long id = n(item, "id");
    var published = contents.publish(id, 0);
    var changed =
        contents.save(
            id,
            new ContentInput(
                "article",
                slug,
                slug,
                "摘要",
                "新正文",
                n(published, "lockVersion"),
                null,
                List.of(n(nextTag, "id")),
                null,
                null,
                List.of()));
    var visible =
        (List<Map<String, Object>>)
            contents
                .list(
                    new ContentQuery(true, "article", "all", slug, null, null, null, false, 1, 10))
                .get("items");
    assertThat(visible).hasSize(1);
    assertThat((List<String>) visible.get(0).get("tagNames"))
        .containsExactly(oldTag.get("name").toString());
    var working =
        (List<Map<String, Object>>)
            contents
                .list(
                    new ContentQuery(false, "article", "all", slug, null, null, null, false, 1, 10))
                .get("items");
    assertThat((List<String>) working.get(0).get("tagNames"))
        .containsExactly(nextTag.get("name").toString());
    contents.publish(id, n(changed, "lockVersion"));
    visible =
        (List<Map<String, Object>>)
            contents
                .list(
                    new ContentQuery(true, "article", "all", slug, null, null, null, false, 1, 10))
                .get("items");
    assertThat((List<String>) visible.get(0).get("tagNames"))
        .containsExactly(nextTag.get("name").toString());
  }

  @Test
  void gifAvatarPreservesAnimationAndUsesSiteReferenceProtection() throws Exception {
    var original = site.read();
    var asset =
        media.upload(
            new MockMultipartFile("file", "avatar.gif", "image/gif", GifFixtures.animation(2)));
    long id = n(asset, "id");
    mvc.perform(get("/api/public/media/" + id)).andExpect(status().isNotFound());
    var values =
        json.convertValue(
            original.get("settings"),
            new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
    values.put("avatarAssetId", id);
    values.put("icpNumber", "桂ICP备2026024037号");
    values.put("navTopOpacity", 0);
    values.put("navScrolledOpacity", 0.95);
    var changed =
        site.save(json.convertValue(values, SiteSettings.class), n(original, "lockVersion"));
    try {
      mvc.perform(get("/api/public/media/" + id))
          .andExpect(status().isOk())
          .andExpect(content().contentType("image/gif"));
      assertThatThrownBy(() -> media.delete(id)).isInstanceOf(ApiException.class);
      var bytes = java.nio.file.Files.readAllBytes(media.path(mediaMapper.find(id)));
      assertThat(new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1))
          .doesNotContain("untrusted metadata");
      try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
        var reader = ImageIO.getImageReaders(stream).next();
        reader.setInput(stream);
        try {
          assertThat(reader.getNumImages(true)).isEqualTo(2);
          assertThat(reader.read(0).getRGB(0, 0) & 0xffffff).isEqualTo(0xff0000);
          assertThat(reader.read(1).getRGB(0, 0) & 0xffffff).isEqualTo(0x0000ff);
          var first =
              (javax.imageio.metadata.IIOMetadataNode)
                  reader.getImageMetadata(0).getAsTree("javax_imageio_gif_image_1.0");
          var control =
              (javax.imageio.metadata.IIOMetadataNode)
                  first.getElementsByTagName("GraphicControlExtension").item(0);
          assertThat(control.getAttribute("delayTime")).isEqualTo("7");
          assertThat(control.getAttribute("disposalMethod")).isEqualTo("restoreToBackgroundColor");
          var loop =
              (javax.imageio.metadata.IIOMetadataNode)
                  first.getElementsByTagName("ApplicationExtension").item(0);
          assertThat(loop.getAttribute("applicationID")).isEqualTo("NETSCAPE");
          assertThat((byte[]) loop.getUserObject()).containsExactly(1, 0, 0);
          var tree =
              (javax.imageio.metadata.IIOMetadataNode)
                  reader.getImageMetadata(1).getAsTree("javax_imageio_gif_image_1.0");
          assertThat(
                  ((javax.imageio.metadata.IIOMetadataNode)
                          tree.getElementsByTagName("GraphicControlExtension").item(0))
                      .getAttribute("delayTime"))
              .isEqualTo("13");
        } finally {
          reader.dispose();
        }
      }
    } finally {
      site.save((SiteSettings) original.get("settings"), n(changed, "lockVersion"));
    }
    assertThat(mediaMapper.isPublic(id)).isFalse();
    media.delete(id);
  }

  @Test
  void gifBoundsAndInvalidAvatarSettingsAreRejected() throws Exception {
    mvc.perform(
            multipart("/api/admin/media")
                .file(new MockMultipartFile("file", "fake.gif", "image/gif", png()))
                .with(csrf()))
        .andExpect(status().isBadRequest());
    mvc.perform(
            multipart("/api/admin/media")
                .file(
                    new MockMultipartFile(
                        "file", "many.gif", "image/gif", GifFixtures.animation(201)))
                .with(csrf()))
        .andExpect(status().isBadRequest());
    var original = site.read();
    var values =
        json.convertValue(
            original.get("settings"),
            new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
    values.put("avatarAssetId", Long.MAX_VALUE);
    mvc.perform(
            put("/api/admin/site")
                .with(csrf())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of("settings", values, "lockVersion", n(original, "lockVersion")))))
        .andExpect(status().isBadRequest());
    values.put("avatarAssetId", null);
    values.put("navTopOpacity", 1.5);
    mvc.perform(
            put("/api/admin/site")
                .with(csrf())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of("settings", values, "lockVersion", n(original, "lockVersion")))))
        .andExpect(status().isBadRequest());
  }

  @Test
  void publishedSnapshotIsPreserved() {
    String type = "article";
    String slug = slug();
    var a = contents.create(input(type, slug, "旧标题", 0));
    long id = n(a, "id");
    var p = contents.publish(id, 0);
    var old = contents.publicDetail(slug);
    var changed =
        contents.save(id, input(type, slug, "新标题", n(p, "lockVersion")));
    assertThat(contents.publicDetail(slug)).isEqualTo(old);
    contents.publish(id, n(changed, "lockVersion"));
    assertThat(contents.publicDetail(slug).title()).isEqualTo("新标题");
    assertThat(contentMapper.revision(n(p, "revisionId")).get("revision_state"))
        .isEqualTo("frozen");
  }

  @Test
  void tagsCoverAndMediaStayIsolated() throws Exception {
    long cover = upload();
    String tagName = "hidden-" + slug();
    var tag = new HashMap<String, Object>(Map.of("name", tagName, "slug", slug()));
    taxonomy.createTag(tag);
    String slug = slug();
    var a = contents.create(input("article", slug, "旧标题", 0));
    long id = n(a, "id");
    var p = contents.publish(id, 0);
    var next =
        new ContentInput(
            "article",
            slug,
            "新标题",
            "新摘要",
            "![图](/api/public/media/" + cover + ")",
            n(p, "lockVersion"),
            null,
            List.of(n(tag, "id")),
            null,
            cover,
            List.of());
    var changed = contents.save(id, next);
    assertThat(contents.publicDetail(slug).coverAssetId()).isNull();
    assertThat(
            contents
                .list(new ContentQuery(true, "", "all", tagName, null, null, null, false, 1, 10))
                .get("total"))
        .isEqualTo(0L);
    assertThat(mediaMapper.isPublic(cover)).isFalse();
    assertThatThrownBy(() -> media.delete(cover)).isInstanceOf(ApiException.class);
    contents.publish(id, n(changed, "lockVersion"));
    assertThat(
            contents
                .list(new ContentQuery(true, "", "all", tagName, null, null, null, false, 1, 10))
                .get("total"))
        .isEqualTo(1L);
    assertThat(
            contents
                .list(
                    new ContentQuery(
                        true, "article", "all", "", n(tag, "id"), null, null, false, 1, 10))
                .get("total"))
        .isEqualTo(1L);
    assertThat(mediaMapper.isPublic(cover)).isTrue();
    mvc.perform(get("/api/public/media/" + cover))
        .andExpect(status().isOk())
        .andExpect(content().contentType("image/png"));
    assertThatThrownBy(() -> taxonomy.deleteTag(n(tag, "id")))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "DELETE FROM revision_tag WHERE revision_id=?", n(changed, "revisionId")))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  }

  @Test
  void uploadsValidateContentAndReferenceDeletionAndSettingsConflict() throws Exception {
    mvc.perform(
            multipart("/api/admin/media")
                .file(
                    new MockMultipartFile(
                        "file", "bad.svg", "image/svg+xml", "<svg onload='x'/>".getBytes()))
                .with(csrf()))
        .andExpect(status().isBadRequest());
    mvc.perform(
            multipart("/api/admin/media")
                .file(
                    new MockMultipartFile("file", "fake.png", "image/png", "not a png".getBytes()))
                .with(csrf()))
        .andExpect(status().isBadRequest());
    mvc.perform(
            multipart("/api/admin/media")
                .file(new MockMultipartFile("file", "wrong.jpg", "image/jpeg", png()))
                .with(csrf()))
        .andExpect(status().isBadRequest());
    mvc.perform(
            multipart("/api/admin/media")
                .file(
                    new MockMultipartFile(
                        "file", "big.png", "image/png", new byte[5 * 1024 * 1024 + 1]))
                .with(csrf()))
        .andExpect(status().isBadRequest());
    long asset = upload();
    var settings = site.read();
    @SuppressWarnings("unchecked")
    var changed = json.convertValue(settings.get("settings"), Map.class);
    changed.put("backgroundAssetId", asset);
    var saved =
        site.save(json.convertValue(changed, SiteSettings.class), n(settings, "lockVersion"));
    assertThatThrownBy(
            () ->
                site.save(
                    json.convertValue(changed, SiteSettings.class), n(settings, "lockVersion")))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> media.delete(asset)).isInstanceOf(ApiException.class);
    assertThat(mediaMapper.isPublic(asset)).isTrue();
    changed.put("backgroundAssetId", null);
    site.save(json.convertValue(changed, SiteSettings.class), n(saved, "lockVersion"));
    var row = mediaMapper.find(asset);
    media.delete(asset);
    assertThat(java.nio.file.Files.exists(media.path(row))).isFalse();
    changed.put("script", "alert(1)");
    mvc.perform(
            put("/api/admin/site")
                .with(csrf())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of("settings", changed, "lockVersion", n(saved, "lockVersion") + 1))))
        .andExpect(status().isBadRequest());
  }

  @Test
  void blankSlugGetsNextNumericSlug() {
    var first = contents.create(input("article", null, "自动地址一", 0));
    var second = contents.create(input("article", null, "自动地址二", 0));
    String firstSlug = (String) first.get("slug"), secondSlug = (String) second.get("slug");
    assertThat(firstSlug).matches("[0-9]+");
    assertThat(secondSlug).matches("[0-9]+");
    assertThat(Long.parseLong(secondSlug)).isGreaterThan(Long.parseLong(firstSlug));
  }

  @Test
  void taxonomyCreateWithoutSlugAssignsNumericSlugAndPages() throws Exception {
    String name = "分页标签" + slug();
    var created =
        json.readValue(
            mvc.perform(
                    post("/api/admin/taxonomy/tags")
                        .with(csrf())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            Map.class);
    assertThat((String) created.get("slug")).matches("[0-9]+");
    var page =
        json.readValue(
            mvc.perform(get("/api/admin/taxonomy/tags/paged").param("q", name))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            Map.class);
    assertThat(((Number) page.get("total")).longValue()).isEqualTo(1L);
    assertThat((List<?>) page.get("items")).hasSize(1);
  }

  @Test
  void markdownImportCreatesDraftArticleWithFrontMatter() throws Exception {
    String md = "---\ntitle: 导入的文章\ntags: [生活, 导入测试]\n---\n# 导入的文章\n\n这是导入的正文第一段。\n";
    var category =
        json.readValue(
            mvc.perform(
                    post("/api/admin/taxonomy/categories")
                        .with(csrf())
                        .contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", "导入分类" + slug()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sortOrder").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            Map.class);
    long categoryId = ((Number) category.get("id")).longValue();
    var result =
        json.readValue(
            mvc.perform(
                    multipart("/api/admin/contents/import")
                        .file(
                            new MockMultipartFile(
                                "files",
                                "imported.md",
                                "text/markdown",
                                md.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        .param("categoryId", String.valueOf(categoryId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            Map.class);
    assertThat(((Number) result.get("created")).intValue()).isEqualTo(1);
    assertThat((List<?>) result.get("failed")).isEmpty();
    @SuppressWarnings("unchecked")
    var item = (Map<String, Object>) ((List<?>) result.get("items")).get(0);
    assertThat(item.get("title")).isEqualTo("导入的文章");
    assertThat((String) item.get("slug")).matches("[0-9]+");
    var stored = contents.detail(((Number) item.get("id")).longValue(), false);
    assertThat(stored.get("publishStatus")).isEqualTo("draft");
    assertThat(((Number) stored.get("categoryId")).longValue()).isEqualTo(categoryId);
    assertThat((String) stored.get("bodyMarkdown")).contains("这是导入的正文第一段");
  }

  @Test
  void identicalUploadIsDeduplicatedByContentHash() throws Exception {
    byte[] bytes = png();
    var first = media.upload(new MockMultipartFile("file", "dup.png", "image/png", bytes));
    var second = media.upload(new MockMultipartFile("file", "dup-again.png", "image/png", bytes));
    assertThat(n(second, "id")).isEqualTo(n(first, "id"));
  }

  @Test
  void workingMetadataAndTaxonomyOnlyBecomePublicOnPublish() throws Exception {
    String slug = slug();
    var tag = new HashMap<String, Object>(Map.of("name", slug, "slug", slug));
    var category =
        new HashMap<String, Object>(Map.of("name", slug, "slug", slug, "sortOrder", 20));
    taxonomy.createTag(tag);
    taxonomy.createCategory(category);
    long categoryId = n(category, "id"), tagId = n(tag, "id"), cover = upload();
    long id = n(contents.create(input("article", slug, "主题", 0)), "id");

    mvc.perform(
            put("/api/admin/contents/" + id)
                .with(csrf())
                .contentType("application/json")
                .content(json.writeValueAsBytes(input("article", null, "变更", 0))))
        .andExpect(status().isBadRequest());
    var saved =
        contents.save(
            id,
            new ContentInput(
                "article", slug, "主题", "摘要", "正文", 0L, "内部说明", List.of(tagId),
                categoryId, cover, List.of()));
    assertThat(saved)
        .containsEntry("categoryId", categoryId)
        .containsEntry("categoryName", slug)
        .containsEntry("coverAssetId", cover)
        .containsEntry("changeNote", "内部说明");
    String tags = "$.tags[?(@.id == " + tagId + ")]";
    String categories = "$.categories[?(@.id == " + categoryId + ")]";
    mvc.perform(get("/api/admin/taxonomy"))
        .andExpect(jsonPath(tags + ".name").value(slug))
        .andExpect(jsonPath(categories + ".name").value(slug));
    mvc.perform(get("/api/public/taxonomy"))
        .andExpect(jsonPath(tags).isEmpty())
        .andExpect(jsonPath(categories).isEmpty());
    mvc.perform(get("/api/public/media/" + cover))
        .andExpect(status().isNotFound())
        .andExpect(header().string("Cache-Control", "no-store"));
    mvc.perform(get("/api/public/contents/" + slug))
        .andExpect(status().isNotFound())
        .andExpect(header().string("Cache-Control", "no-store"));
    int before = publicTagCount();

    var published = contents.publish(id, n(saved, "lockVersion"));
    assertThat(publicTagCount()).isEqualTo(before + 1);
    mvc.perform(get("/api/public/media/" + cover))
        .andExpect(status().isOk())
        .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")));
    mvc.perform(get("/api/public/taxonomy"))
        .andExpect(header().string("Cache-Control", "public, max-age=60, stale-while-revalidate=300"))
        .andExpect(jsonPath(tags + ".count").value(1))
        .andExpect(jsonPath(categories + ".count").value(1));
    var removed = contents.save(id, input("article", slug, "新版", n(published, "lockVersion")));
    assertThat(removed.get("categoryId")).isNull();
    assertThat(removed.get("coverAssetId")).isNull();
    mvc.perform(get("/api/public/contents/" + slug))
        .andExpect(jsonPath("$.categoryId").value(categoryId))
        .andExpect(jsonPath("$.coverAssetId").value(cover))
        .andExpect(jsonPath("$.changeNote").doesNotExist());
    assertThat(publicTagCount()).isEqualTo(before + 1);
    contents.publish(id, n(removed, "lockVersion"));
    assertThat(publicTagCount()).isEqualTo(before);
    mvc.perform(get("/api/public/taxonomy"))
        .andExpect(jsonPath(tags).isEmpty())
        .andExpect(jsonPath(categories).isEmpty());
  }

  private int publicTagCount() throws Exception {
    var response = mvc.perform(get("/api/public/summary")).andExpect(status().isOk()).andReturn();
    return json.readTree(response.getResponse().getContentAsByteArray()).at("/counts/tags").asInt();
  }

  @Test
  void homeCountsFullPartialAndOutOfRangePagesWithoutDrafts() throws Exception {
    String keyword = slug();
    for (int i = 0; i < 4; i++) {
      var item = contents.create(input("article", slug(), keyword + i, 0));
      if (i < 3) contents.publish(n(item, "id"), 0);
    }
    for (int page = 1; page <= 3; page++) {
      var query = new ContentQuery(false, "", "all", " " + keyword + " ", null, null, null, true, page, 2);
      assertThat(contents.list(query)).containsEntry("total", 4L);
      var result = contents.publicList(query);
      assertThat(result.total()).isEqualTo(3);
      assertThat(result.items()).hasSize(3 - page);
      assertThat(result.items()).allMatch(item -> item.contentType().equals("article"));
    }
    mvc.perform(get("/api/public/contents").param("home", "true").param("q", keyword))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(3));
    mvc.perform(get("/api/admin/taxonomy/tags/paged").param("page", "2147483647"))
        .andExpect(status().isBadRequest());
  }

  private MockMultipartFile markdown(String name, String body) {
    return new MockMultipartFile("files", name, "text/markdown", body.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void importRollsBackOnlyTheFailedFilesAndPreservesUtf8AndMetadata() throws Exception {
    String unused = slug(), tag = slug();
    String missingMedia = "---\ntags: [" + unused + "]\n---\n![图](/api/public/media/9223372036854775807)";
    String valid = "\uFEFF---\r\ntitle: 测试\r\ndescription: 简介\r\ntags:\r\n  - "
        + tag + "\r\n  - " + tag.toUpperCase(Locale.ROOT) + "\r\n---\r\n正文";
    var response =
        mvc.perform(
                multipart("/api/admin/contents/import")
                    .file(markdown("broken.md", missingMedia))
                    .file(markdown("long.md", "a".repeat(ContentInput.MAX_BODY + 1)))
                    .file(new MockMultipartFile("files", "encoding.md", "text/markdown", new byte[] {(byte) 0xff}))
                    .file(markdown("ok.markdown", valid))
                    .with(csrf()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.created").value(1))
            .andExpect(jsonPath("$.failed.length()").value(3))
            .andExpect(jsonPath("$.failed[0].file").value("broken.md"))
            .andExpect(jsonPath("$.failed[1].file").value("long.md"))
            .andExpect(jsonPath("$.failed[2].file").value("encoding.md"))
            .andReturn();
    assertThat(taxonomy.findTagByName(unused)).isNull();
    var id = json.readTree(response.getResponse().getContentAsByteArray()).at("/items/0/id").asLong();
    assertThat(contents.detail(id, false))
        .containsEntry("title", "测试")
        .containsEntry("summary", "简介")
        .containsEntry("bodyMarkdown", "正文")
        .containsEntry("tagIds", List.of(n(taxonomy.findTagByName(tag), "id")));
  }

  @Test
  void nonArticleTypesAreRejected() {
    assertThatThrownBy(() -> contents.create(input("website", slug(), "网站", 0)))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> contents.create(input("work", slug(), "作品", 0)))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> contents.create(input("tutorial", slug(), "教程", 0)))
        .isInstanceOf(ApiException.class);
    assertThatThrownBy(() -> contents.create(input("deal", slug(), "活动", 0)))
        .isInstanceOf(ApiException.class);
  }
}
