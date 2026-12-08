package com.resourceallocator.controller;
// AI-generated (Claude Code, Claude Opus 5.5)

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.resourceallocator.auth.ApiKeyAuthInterceptor;
import com.resourceallocator.auth.ApiKeyHasher;
import com.resourceallocator.model.Job;
import com.resourceallocator.model.JobStatus;
import com.resourceallocator.model.Organization;
import com.resourceallocator.model.Resource;
import com.resourceallocator.model.ResourceType;
import com.resourceallocator.repository.JobRepository;
import com.resourceallocator.repository.OrganizationRepository;
import com.resourceallocator.repository.ResourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * Exercises the {@link ResourceController} status endpoint through the full
 * Spring stack against the in-memory test database. Each test runs in a
 * transaction that is rolled back afterwards.
 */
@SpringBootTest
@Transactional
class ResourceApiTest {

    private static final String API_KEY = "test-api-key";

    private static final String OTHER_API_KEY = "other-api-key";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private ResourceRepository resourceRepository;

    @Autowired
    private JobRepository jobRepository;

    private MockMvc mockMvc;

    private Organization organization;

    private Organization otherOrganization;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        organization = organizationRepository.save(new Organization(
                "test-org", ApiKeyHasher.hash(API_KEY), 4, 2));
        otherOrganization = organizationRepository.save(new Organization(
                "other-org", ApiKeyHasher.hash(OTHER_API_KEY), 4, 2));
    }

    @Nested
    @DisplayName("POST /resources")
    class AddResource {

        @Test
        void addResourceWithoutApiKeyIsUnauthorized() throws Exception {
            mockMvc.perform(post("/resources")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cpuBody()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void addResourceWithUnknownApiKeyIsUnauthorized() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, "nope")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cpuBody()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void invalidApiKeyIsRejectedBeforeBodyValidation() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, "nope")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void addResourceCreatesCpuResource() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cpuBody()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").isNumber())
                    .andExpect(jsonPath("$.resourceType").value("CPU"))
                    .andExpect(jsonPath("$.memoryGb").value(32))
                    .andExpect(jsonPath("$.cores").value(8))
                    .andExpect(jsonPath("$.online").value(true))
                    .andExpect(header().string("Location",
                            matchesPattern(".*/resources/\\d+$")));
        }

        @Test
        void addResourceCreatesGpuResource() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(gpuBody()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").isNumber())
                    .andExpect(jsonPath("$.resourceType").value("GPU"))
                    .andExpect(jsonPath("$.memoryGb").value(32))
                    .andExpect(jsonPath("$.online").value(true))
                    .andExpect(header().string("Location",
                            matchesPattern(".*/resources/\\d+$")));
        }

        @Test
        void addResourceRejectsGpuWithCores() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"GPU\", \"memoryGb\": 32, \"cores\": 1, \"online\": true}"))
                    .andExpect(status().isBadRequest());
        }
        
        @Test
        void addResourceRejectsMissingFields() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"GPU\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors", hasSize(2)));
        }

        @Test 
        void addResourceRejectsZeroMemory() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"GPU\", \"memoryGb\": 0, \"online\": true}"))
                    .andExpect(status().isBadRequest());
        }

        @Test 
        void addResourceAcceptsMinimumMemory() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"GPU\", \"memoryGb\": 1, \"online\": true}"))
                    .andExpect(status().isCreated());
        }

        @Test
        void addResourceRejectsCpuWithZeroCores() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"CPU\", "
                            + "\"memoryGb\": 32, \"cores\": 0, \"online\": true}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void addResourceAcceptsMinimumCores() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"CPU\", "
                            + "\"memoryGb\": 32, \"cores\": 1, \"online\": true}"))
                    .andExpect(status().isCreated());
        }
        
        @Test
        void addResourceRejectsCpuWithoutCores() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"CPU\", "
                            + "\"memoryGb\": 32, \"online\": true}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void addResourceRejectsUnknownResourceType() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"resourceType\": \"TPU\", "
                            + "\"memoryGb\": 32, \"online\": true}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void addResourceRejectsMissingResourceType() throws Exception {
            mockMvc.perform(post("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"memoryGb\": 32, \"online\": true}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("PATCH /resources/{id}")
    class UpdateResource {

        @Test
        void updateResourceTakesResourceOffline() throws Exception {
            Resource resource = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(patch("/resources/" + resource.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(resource.getId()))
                    .andExpect(jsonPath("$.online").value(false));
        }

        // BEGIN AI-generated (Claude Code, Claude Opus 5.5)
        @Test
        void updateResourceHeldByRunningJobIsConflict() throws Exception {
            Resource gpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, true));
            Job running = new Job(organization.getId(), ResourceType.GPU, 1, 40,
                    null, 1);
            running.setStatus(JobStatus.RUNNING);
            running.setStartedAt(Instant.now());
            running.setLeaseEnd(Instant.now().plusSeconds(3600));
            running = jobRepository.saveAndFlush(running);
            jobRepository.assignResource(running.getId(), gpu.getId());

            mockMvc.perform(patch("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": false}"))
                    .andExpect(status().isConflict());
            assertThat(resourceRepository.findById(gpu.getId()).orElseThrow()
                    .isOnline()).isTrue();
        }

        @Test
        void updateResourceHeldByExpiredJobGoesOffline() throws Exception {
            Resource gpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, true));
            Job expired = new Job(organization.getId(), ResourceType.GPU, 1, 40,
                    null, 1);
            expired.setStatus(JobStatus.RUNNING);
            expired.setStartedAt(Instant.now().minusSeconds(7200));
            expired.setLeaseEnd(Instant.now().minusSeconds(3600));
            expired = jobRepository.saveAndFlush(expired);
            jobRepository.assignResource(expired.getId(), gpu.getId());

            mockMvc.perform(patch("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.online").value(false));
            assertThat(jobRepository.findById(expired.getId()).orElseThrow()
                    .getStatus()).isEqualTo(JobStatus.DONE);
        }

        @Test
        void updateResourceCanBringOfflineResourceOnline() throws Exception {
            Resource gpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, false));

            mockMvc.perform(patch("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.online").value(true));
        }

        // End AI-Generated

        @Test
        void updateResourceOfAnotherOrganizationIsNotFound() throws Exception {
            Resource foreign = resourceRepository.save(new Resource(
                    otherOrganization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(patch("/resources/" + foreign.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": false}"))
                    .andExpect(status().isNotFound());
        }

        @Test
        void updateResourceRequiresOnlineFlag() throws Exception {
            Resource resource = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(patch("/resources/" + resource.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void updateResourceRejectsUnknownResource() throws Exception {
            long invalidId = 4L;

            mockMvc.perform(patch("/resources/" + invalidId)
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": true}"))
                    .andExpect(status().isNotFound());
        }
        
        @Test
        void updateResourceWithoutApiKeyIsUnauthorized() throws Exception {
            mockMvc.perform(patch("/resources/1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"online\": false}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @DisplayName("GET /resources")
    class ListResources {

        @Test
        void listResourcesReturnsOnlyCallersResourcesIncludingOffline()
                throws Exception {
            Resource cpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.CPU, 32, 8, true));
            Resource gpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, false));
            resourceRepository.save(new Resource(
                    otherOrganization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resources", hasSize(2)))
                    .andExpect(jsonPath("$.resources[0].id").value(cpu.getId()))
                    .andExpect(jsonPath("$.resources[0].resourceType")
                            .value("CPU"))
                    .andExpect(jsonPath("$.resources[0].cores").value(8))
                    .andExpect(jsonPath("$.resources[0].online").value(true))
                    .andExpect(jsonPath("$.resources[0].status")
                            .value("AVAILABLE"))
                    .andExpect(jsonPath("$.resources[1].id").value(gpu.getId()))
                    .andExpect(jsonPath("$.resources[1].resourceType")
                            .value("GPU"))
                    .andExpect(jsonPath("$.resources[1].online").value(false))
                    .andExpect(jsonPath("$.resources[1].status")
                            .value("OFFLINE"));
        }

        @Test
        void listResourcesShowsResourceHeldByJobTheDispatcherStarts()
                throws Exception {
            Resource cpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.CPU, 32, 8, true));
            Job job = jobRepository.save(new Job(
                    organization.getId(), ResourceType.CPU, 1, 16, 4, 2));

            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resources[0].id").value(cpu.getId()))
                    .andExpect(jsonPath("$.resources[0].status").value("IN_USE"))
                    .andExpect(jsonPath("$.resources[0].runningJobId")
                            .value(job.getId()))
                    .andExpect(jsonPath("$.summary.cpu.limit").value(4))
                    .andExpect(jsonPath("$.summary.cpu.inUse").value(1))
                    .andExpect(jsonPath("$.summary.cpu.remaining").value(3))
                    .andExpect(jsonPath("$.summary.cpu.freeResources").value(0))
                    .andExpect(jsonPath("$.summary.gpu.limit").value(2))
                    .andExpect(jsonPath("$.summary.gpu.inUse").value(0));
        }

        @Test
        void listResourcesAppliesCaseInsensitiveTypeAndMemoryFilters()
                throws Exception {
            resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.CPU, 128, 8, true));
            resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 40, null, true));
            Resource bigGpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("resourceType", "gpu")
                    .param("minMemoryGb", "64"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resources", hasSize(1)))
                    .andExpect(jsonPath("$.resources[0].id")
                            .value(bigGpu.getId()))
                    .andExpect(jsonPath("$.summary.cpu.freeResources").value(1));
        }

        @Test
        void listResourcesById() throws Exception {
            resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.CPU, 32, 8, true));
            Resource gpu = resourceRepository.save(new Resource(
                    organization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("id", gpu.getId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resources", hasSize(1)))
                    .andExpect(jsonPath("$.resources[0].id").value(gpu.getId()));
        }

        @Test
        void listResourcesByAnotherOrganizationsIdIsNotFound() throws Exception {
            Resource foreign = resourceRepository.save(new Resource(
                    otherOrganization.getId(), ResourceType.GPU, 80, null, true));

            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("id", foreign.getId().toString()))
                    .andExpect(status().isNotFound());
        }

        @Test
        void listResourcesRejectsInvalidFilters() throws Exception {
            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("resourceType", "tpu"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("minCores", "0"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("minMemoryGb", "0"))
                    .andExpect(status().isBadRequest());
        }

        @Test 
        void listResourcesAcceptsMinimumFilterValues() throws Exception {
            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("minCores", "1"))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY)
                    .param("minMemoryGb", "1"))
                    .andExpect(status().isOk());
        }

        @Test
        void listResourcesWithoutApiKeyIsUnauthorized() throws Exception {
            mockMvc.perform(get("/resources"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // AI-generated (Claude, Claude Opus 5.5), reviewed by Rob

    @Nested
    @DisplayName("DELETE /resources/{id}")
    class DeleteResource {

        @Test
        void deleteFreeResourceReturnsIdAndRemovesIt() throws Exception {
            Resource gpu = gpu(organization, true);

            mockMvc.perform(delete("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.deletedResourceId").value(gpu.getId()));

            assertThat(resourceRepository.findById(gpu.getId())).isEmpty();
        }

        @Test
        void deleteOfflineResourceSucceeds() throws Exception {
            Resource gpu = gpu(organization, false);

            mockMvc.perform(delete("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk());
        }

        @Test
        void deletedResourceIsNoLongerListed() throws Exception {
            Resource kept = gpu(organization, true);
            Resource deleted = gpu(organization, true);

            mockMvc.perform(delete("/resources/" + deleted.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk());

            mockMvc.perform(get("/resources")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resources", hasSize(1)))
                    .andExpect(jsonPath("$.resources[0].id").value(kept.getId()));
        }

        @Test
        void deleteResourceUsedByFinishedJobRemovesItsAssignments()
                throws Exception {
            Resource gpu = gpu(organization, true);
            Job done = job(JobStatus.DONE, null);
            jobRepository.assignResource(done.getId(), gpu.getId());

            mockMvc.perform(delete("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk());

            // Push the pending delete to the database, which cascades it to
            // job_resource (V2 migration), before reading the table directly.
            resourceRepository.flush();
            assertThat(jobRepository.findResourceIdsByJobId(done.getId()))
                    .isEmpty();
            assertThat(jobRepository.findById(done.getId())).isPresent();
        }

        @Test
        void deleteResourceHeldByRunningJobIsConflict() throws Exception {
            Resource gpu = gpu(organization, true);
            Job running = job(JobStatus.RUNNING,
                    Instant.now().plusSeconds(3600));
            jobRepository.assignResource(running.getId(), gpu.getId());

            mockMvc.perform(delete("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isConflict());

            assertThat(resourceRepository.findById(gpu.getId())).isPresent();
        }

        @Test
        void deleteResourceWhoseJobLeaseEndedSucceeds() throws Exception {
            Resource gpu = gpu(organization, true);
            Job expired = job(JobStatus.RUNNING,
                    Instant.now().minusSeconds(3600));
            jobRepository.assignResource(expired.getId(), gpu.getId());

            mockMvc.perform(delete("/resources/" + gpu.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isOk());

            assertThat(jobRepository.findById(expired.getId()).orElseThrow()
                    .getStatus()).isEqualTo(JobStatus.DONE);
        }

        @Test
        void deleteOtherOrganizationsResourceIsNotFound() throws Exception {
            Resource foreign = gpu(otherOrganization, true);

            mockMvc.perform(delete("/resources/" + foreign.getId())
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isNotFound());

            assertThat(resourceRepository.findById(foreign.getId())).isPresent();
        }

        @Test
        void deleteUnknownResourceIsNotFound() throws Exception {
            mockMvc.perform(delete("/resources/999999")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isNotFound());
        }

        @Test
        void deleteResourceWithNonNumericIdIsBadRequest() throws Exception {
            mockMvc.perform(delete("/resources/abc")
                    .header(ApiKeyAuthInterceptor.API_KEY_HEADER, API_KEY))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void deleteResourceWithoutApiKeyIsUnauthorized() throws Exception {
            Resource gpu = gpu(organization, true);

            mockMvc.perform(delete("/resources/" + gpu.getId()))
                    .andExpect(status().isUnauthorized());

            assertThat(resourceRepository.findById(gpu.getId())).isPresent();
        }
    }

    private Resource gpu(final Organization owner, final boolean online) {
        return resourceRepository.saveAndFlush(new Resource(
                owner.getId(), ResourceType.GPU, 80, null, online));
    }

    // Saves one of the organization's GPU jobs in the given state. A
    // started job gets a lease ending at leaseEnd.
    private Job job(final JobStatus status, final Instant leaseEnd) {
        Job job = new Job(organization.getId(), ResourceType.GPU, 1, 40,
                null, 1);
        job.setStatus(status);
        if (leaseEnd != null) {
            job.setStartedAt(leaseEnd.minusSeconds(3600));
            job.setLeaseEnd(leaseEnd);
        }
        return jobRepository.saveAndFlush(job);
    }

    // End AI-generated

    private static String cpuBody() {
        return "{\"resourceType\": \"CPU\", \"memoryGb\": 32, "
                + "\"cores\": 8, \"online\": true}";
    }

    private static String gpuBody() {
        return "{\"resourceType\": \"GPU\", \"memoryGb\": 32, "
                + "\"online\": true}";
    }
}
