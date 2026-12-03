package com.coolstuff.minigit.api;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.coolstuff.minigit.core.ObjectId;
import com.coolstuff.minigit.core.Repository;
import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class RepositoryControllerTest {

    private static final String HELLO_HASH = "3b18e512dba79e4c8300dd08aeb37f8e728b8dad";

    @TempDir
    static Path repoRoot;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("minigit.repo-path", () -> repoRoot.toString());
    }

    @Autowired
    MockMvc mockMvc;

    private String postObject(String id, String type, String body) throws Exception {
        MvcResult post = mockMvc.perform(post("/repos/" + id + "/objects?type=" + type)
                        .content(body.getBytes(UTF_8)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(post.getResponse().getContentAsString(), "$.hash");
    }

    @Test
    void postThenGetObjectRoundTrips() throws Exception {
        MvcResult post = mockMvc.perform(post("/repos/demo/objects?type=blob")
                        .content("hello".getBytes(UTF_8)))
                .andExpect(status().isOk())
                .andReturn();
        String hash = JsonPath.read(post.getResponse().getContentAsString(), "$.hash");
        mockMvc.perform(get("/repos/demo/objects/" + hash))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Git-Object-Type", "blob"))
                .andExpect(content().bytes("hello".getBytes(UTF_8)));
    }

    @Test
    void blobHashMatchesRealGit() throws Exception {
        mockMvc.perform(post("/repos/fixture/objects?type=blob").content("hello world\n".getBytes(UTF_8)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hash").value(HELLO_HASH));
    }

    @Test
    void getLogReturnsEmptyListForFreshRepo() throws Exception {
        mockMvc.perform(get("/repos/demo/log"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void unknownHashIs404NotFound() throws Exception {
        mockMvc.perform(get("/repos/demo/objects/" + "0".repeat(40)))
                .andExpect(status().isNotFound());
    }

    @Test
    void malformedHashIs400() throws Exception {
        mockMvc.perform(get("/repos/demo/objects/not-a-hash")).andExpect(status().isBadRequest());
    }

    @Test
    void badOrMissingTypeIs400() throws Exception {
        mockMvc.perform(post("/repos/demo/objects?type=tag").content("x".getBytes(UTF_8)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/repos/demo/objects").content("x".getBytes(UTF_8)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void malformedTreeOrCommitBodyIs400() throws Exception {
        mockMvc.perform(post("/repos/demo/objects?type=commit").content("garbage".getBytes(UTF_8)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/repos/demo/objects?type=tree").content("garbage".getBytes(UTF_8)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidRepoIdsAreRejectedAndNothingIsCreatedOutsideRoot() throws Exception {
        mockMvc.perform(get("/repos/../log")).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/repos/../objects/" + HELLO_HASH)).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/repos/.../log").accept(MediaType.ALL)).andExpect(status().isOk());
        mockMvc.perform(get("/repos/bad%20id/log")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/repos/%2e%2e/log")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/repos/a%5Cb/log")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/repos/./log")).andExpect(status().is4xxClientError());
        assertTrue(Files.notExists(repoRoot.resolveSibling(".minigit")));
    }

    @Test
    void commitWithEmptyIndexIs409() throws Exception {
        mockMvc.perform(post("/repos/emptyidx/commits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"m\",\"author\":\"A <a@b.c>\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("nothing to commit")));
    }

    @Test
    void commitRequestWithoutMessageOrAuthorIs400() throws Exception {
        mockMvc.perform(post("/repos/demo/commits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"author\":\"A <a@b.c>\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/repos/demo/commits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"m\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void commitStagedFilesThenLogShowsIt() throws Exception {
        // Touch the repo through the API so it is lazily initialised, then stage on disk via core.
        postObject("withcommit", "blob", "init");
        Path dir = repoRoot.resolve("withcommit");
        Files.writeString(dir.resolve("a.txt"), "hello world\n");
        Repository.open(dir).add(Path.of("a.txt"));

        MvcResult res = mockMvc.perform(post("/repos/withcommit/commits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"first\",\"author\":\"A <a@b.c>\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String hash = JsonPath.read(res.getResponse().getContentAsString(), "$.hash");

        mockMvc.perform(get("/repos/withcommit/log"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].hash").value(hash))
                .andExpect(jsonPath("$[0].message").value("first"))
                .andExpect(jsonPath("$[0].author").value("A <a@b.c>"));
        mockMvc.perform(get("/repos/withcommit/objects/" + hash))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Git-Object-Type", "commit"));
        ObjectId.fromHex(hash);
    }

    @Test
    void treePostedViaApiRoundTrips() throws Exception {
        String blob = postObject("treerepo", "blob", "hello world\n");
        byte[] entry = ("100644 f.txt\0").getBytes(UTF_8);
        byte[] raw = new byte[entry.length + 20];
        System.arraycopy(entry, 0, raw, 0, entry.length);
        System.arraycopy(ObjectId.fromHex(blob).toBytes(), 0, raw, entry.length, 20);
        MvcResult res = mockMvc.perform(post("/repos/treerepo/objects?type=tree").content(raw))
                .andExpect(status().isOk()).andReturn();
        String tree = JsonPath.read(res.getResponse().getContentAsString(), "$.hash");
        mockMvc.perform(get("/repos/treerepo/objects/" + tree))
                .andExpect(header().string("X-Git-Object-Type", "tree"))
                .andExpect(content().bytes(raw));
    }

    @Test
    void formEncodedPostIs415InsteadOfStoringEmptyBlob() throws Exception {
        mockMvc.perform(post("/repos/formrepo/objects?type=blob")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("hello".getBytes(UTF_8)))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(post("/repos/formrepo/objects?type=blob")
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .content("hello".getBytes(UTF_8)))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void textPlainAndOctetStreamPostsAreAccepted() throws Exception {
        for (MediaType type : new MediaType[] {MediaType.TEXT_PLAIN, MediaType.APPLICATION_OCTET_STREAM}) {
            mockMvc.perform(post("/repos/ctrepo/objects?type=blob")
                            .contentType(type)
                            .content("hello world\n".getBytes(UTF_8)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hash").value(HELLO_HASH));
        }
    }

    @Test
    void getOnUnknownRepoLeavesNoDirectoryBehind() throws Exception {
        mockMvc.perform(get("/repos/ghost/log"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/repos/ghost/objects/" + HELLO_HASH)).andExpect(status().isNotFound());
        assertTrue(Files.notExists(repoRoot.resolve("ghost")));
    }

    @BeforeAll
    static void ensureRoot() throws IOException {
        Files.createDirectories(repoRoot);
    }
}
