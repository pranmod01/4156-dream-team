<!-- AI Generated (Claude Code Opus 5.5) -->

# API Tests

This page maps each endpoint's input partitions to the API tests that cover
them. All API tests are `@SpringBootTest` + MockMvc classes in
`src/test/java/com/resourceallocator/controller/`. Each test runs in a
transaction that is rolled back afterwards. Each endpoint's tests are in a
`@Nested` class named after the endpoint.

| Test class | Endpoints |
|---|---|
| `ClientApiTest` | `POST /clients`, `PATCH /clients/me` |
| `ResourceApiTest` | `POST /resources`, `PATCH /resources/{id}`, `GET /resources`, `DELETE /resources/{id}` |
| `JobApiTest` | `POST /jobs`, `GET /jobs/{id}`, `DELETE /jobs/{id}` |
| `JobQueueApiTest` | `GET /jobs/queue` |

Type: `V` = valid, `I` = invalid, `B` = boundary.

## API key header (`X-API-Key`)

Every endpoint except `POST /clients` needs an API key.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| header | missing | `I` | 401 | `ClientApiTest.updateLimitsWithoutApiKeyIsUnauthorized`, `ResourceApiTest.addResourceWithoutApiKeyIsUnauthorized`, `ResourceApiTest.updateResourceWithoutApiKeyIsUnauthorized`, `ResourceApiTest.listResourcesWithoutApiKeyIsUnauthorized`, `ResourceApiTest.deleteResourceWithoutApiKeyIsUnauthorized`, `JobApiTest.addJobWithoutApiKeyIsUnauthorized`, `JobApiTest.getJobStatusWithoutApiKeyIsUnauthorized`, `JobApiTest.deleteJobWithoutApiKeyIsUnauthorized`, `JobQueueApiTest.jobQueueWithoutApiKeyIsUnauthorized` |
| header | unknown key | `I` | 401 | `ClientApiTest.updateLimitsRejectsInvalidApiKey`, `ResourceApiTest.addResourceWithUnknownApiKeyIsUnauthorized` |
| header | unknown key and invalid body | `I` | 401, checked before the body is validated | `ResourceApiTest.invalidApiKeyIsRejectedBeforeBodyValidation` |
| header | key issued by `POST /clients` | `V` | accepted | `ClientApiTest.issuedApiKeyAuthenticatesTheNewClient` |

The valid-key partition is exercised by every other test below.

## ClientController

### POST /clients

No API key needed. Fixture: an organization named `test-org` already exists.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| whole body | all fields valid | `V` | 201 with id, limits, createdAt, apiKey | `createClientNeedsNoApiKeyAndReturnsKey` |
| `orgName` | blank (`"  "`) | `I` | 400 | `createClientRejectsBlankName` |
| `orgName` | exactly 255 characters | B | 201 | `createClientAcceptsNameAtMaxLength` |
| `orgName` | 256 characters | `B/I` | 400 (1 error) | `createClientRejectsNameOverMaxLength` |
| `orgName` | already used | `I` | 409 | `createClientRejectsDuplicateName` |
| `maxCpus`, `maxGpus` | missing | `I` | 400 (2 errors) | `createClientRejectsMissingFields` |
| `maxCpus`, `maxGpus` | negative | `B/I` | 400 | `createClientRejectsNegativeLimits` |
| `maxCpus`, `maxGpus` | zero | `B/V` | 201 | `createClientAcceptsZeroLimit` |
| `maxCpus`, `maxGpus` | positive (8, 2) | `V` | 201 | `createClientNeedsNoApiKeyAndReturnsKey` |

### PATCH /clients/me

Fixture: the caller's limits are 4 CPUs and 2 GPUs.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| body | only one limit given | `V` | 200; the other limit is unchanged | `updateLimitsChangesOnlyTheGivenLimit` |
| body | `{}` (no limit given) | `I` | 400 | `updateLimitsRejectsEmptyBody` |
| `maxCpus`, `maxGpus` | negative (-1) | `B/I` | 400 (2 errors) | `updateLimitsRejectsNegativeLimits` |
| `maxCpus`, `maxGpus` | zero | `B/V` | 200 | `updateLimitsAcceptsZero` |
| `maxGpus` | below what a queued job needs (1 < 2) | `I` | 409 | `updateLimitsRejectsLimitBelowAQueuedJob` |
| `maxGpus` | exactly what a queued job needs (2) | B | 200 | `updateLimitsRejectsLimitBelowAQueuedJob` |
| `maxGpus` | lowered below current running usage | `V` | 200; running job keeps going, new job waits | `loweringLimitKeepsRunningJobsAndHoldsNewOnes` |
| `maxGpus` | raised | `V` | 200; a waiting job starts at once | `raisingLimitStartsWaitingJobsAtOnce` |
| `maxGpus` | lowered, then a job over it is submitted | `V` | the new limit is enforced by `POST /jobs` (400) | `submittingJobUsesTheUpdatedLimit` |

## ResourceController

### POST /resources

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| whole body | valid CPU with cores | `V` | 201 with Location header | `addResourceCreatesCpuResource` |
| whole body | valid GPU without cores | `V` | 201 | `addResourceCreatesGpuResource` |
| `resourceType` | unknown value (`TPU`) | `I` | 400 | `addResourceRejectsUnknownResourceType` |
| `resourceType` | missing | `I` | 400 | `addResourceRejectsMissingResourceType` |
| `memoryGb`, `online` | missing | `I` | 400 (2 errors) | `addResourceRejectsMissingFields` |
| `memoryGb` | zero | `B/I` | 400 | `addResourceRejectsZeroMemory` |
| `memoryGb` | one | `B/V` | 201 | `addResourceAcceptsMinimumMemory` |
| `cores` | zero | `B/I` | 400 | `addResourceRejectsCpuWithZeroCores` |
| `cores` | one | `B/V` | 201 | `addResourceAcceptsMinimumCores` |
| `cores` | missing for a CPU | `I` | 400 | `addResourceRejectsCpuWithoutCores` |
| `cores` | included for a GPU | `I` | 400 | `addResourceRejectsGpuWithCores` |

### PATCH /resources/{id}

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `online` | `false` on a free resource | `V` | 200, offline | `updateResourceTakesResourceOffline` |
| `online` | `true` on an offline resource | `V` | 200, online | `updateResourceCanBringOfflineResourceOnline` |
| `online` | missing | `I` | 400 | `updateResourceRequiresOnlineFlag` |
| `online` | `false` while held by a running job | `I` | 409; the resource stays online | `updateResourceHeldByRunningJobIsConflict` |
| `online` | `false` while held by a job whose lease ended | B | 200; the job is marked DONE | `updateResourceHeldByExpiredJobGoesOffline` |
| `{id}` | an unknown resource | `I` | 404 | `updateResourceRejectsUnknownResource` |
| `{id}` | another organization's resource | `I` | 404 | `updateResourceOfAnotherOrganizationIsNotFound` |

### GET /resources

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| no filters | caller has online and offline resources; another org has one | `V` | 200; only the caller's resources, offline included | `listResourcesReturnsOnlyCallersResourcesIncludingOffline` |
| no filters | a queued job can start | `V` | 200; the resource is shown IN_USE and the usage summary is updated | `listResourcesShowsResourceHeldByJobTheDispatcherStarts` |
| `resourceType` + `minMemoryGb` | lowercase type, memory filter | `V` | 200; only matching resources | `listResourcesAppliesCaseInsensitiveTypeAndMemoryFilters` |
| `resourceType` | unknown value (`tpu`) | `I` | 400 | `listResourcesRejectsInvalidFilters` |
| `minCores` | 0 | `B/I` | 400 | `listResourcesRejectsInvalidFilters` |
| `minCores` | 1 | `B/V` | 200 | `listResourcesAcceptsMinimumFilterValues` |
| `minMemoryGb` | 0 | `B/I` | 400 | `listResourcesRejectsInvalidFilters` |
| `minMemoryGb` | 1 | `B/V` | 200 | `listResourcesAcceptsMinimumFilterValues` |
| `id` | caller's resource | `V` | 200; that resource only | `listResourcesById` |
| `id` | another organization's resource | `I` | 404 | `listResourcesByAnotherOrganizationsIdIsNotFound` |

### DELETE /resources/{id}

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `{id}` | free, online resource | `V` | 200 with `deletedResourceId`; removed | `deleteFreeResourceReturnsIdAndRemovesIt` |
| `{id}` | offline resource | `V` | 200 | `deleteOfflineResourceSucceeds` |
| `{id}` | used by a finished job | `V` | 200; its job assignments are removed, the job is kept | `deleteResourceUsedByFinishedJobRemovesItsAssignments` |
| `{id}` | held by a running job | `I` | 409; not removed | `deleteResourceHeldByRunningJobIsConflict` |
| `{id}` | held by a job whose lease ended | B | 200; the job is marked DONE | `deleteResourceWhoseJobLeaseEndedSucceeds` |
| `{id}` | another organization's resource | `I` | 404; not removed | `deleteOtherOrganizationsResourceIsNotFound` |
| `{id}` | does not exist | `I` | 404 | `deleteUnknownResourceIsNotFound` |
| `{id}` | not a number (`abc`) | `I` | 400 | `deleteResourceWithNonNumericIdIsBadRequest` |

## JobController

### POST /jobs

Fixture: the caller's limits are 4 CPUs and 2 GPUs.

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| whole body | valid GPU job, a matching resource is free | `V` | 201 RUNNING, with Location and resourceIds | `addJobStartsAtOnceWhenAResourceIsFree` |
| whole body | valid GPU job, no resource free | `V` | 201 QUEUED, no resourceIds | `addJobStaysQueuedWhenNoResourceIsFree` |
| whole body | only offline or other organizations' resources match | `V` | 201 QUEUED | `addJobDoesNotUseOfflineOrOtherOrganizationsResources` |
| `resourceType` | missing | `I` | 400 | `addJobRejectsMissingType` |
| `minCores` | CPU job, resource has enough cores | `V` | 201 RUNNING | `addCpuJobStartsOnCpuWithEnoughCores` |
| `minCores` | missing for a CPU job | `I` | 400 | `addJobRejectsCpuJobWithoutCores` |
| `minCores` | included for a GPU job | `I` | 400 | `addJobRejectsGpuJobWithCores` |
| `minCores` | 0 | `B/I` | 400 | `addJobRejectsCpuJobWithZeroCores` |
| `minCores` | -1 | `I` | 400 | `addJobRejectsCpuJobWithNegativeCores` |
| `minMemoryGb` | 0 | `B/I` | 400 | `addJobRejectsZeroMemory` |
| `minMemoryGb` | -1 | `I` | 400 | `addJobRejectsNonPositiveValues` |
| `unitsRequested`, `minMemoryGb`, `maxDurationHours` | missing | `I` | 400 (3 errors) | `addJobRejectsMissingFields` |
| `unitsRequested` | 0 | `B/I` | 400 | `addJobRejectsNonPositiveValues` |
| `maxDurationHours` | 0 | `B/I` | 400 | `addJobRejectsNonPositiveValues` |
| `unitsRequested` | above the usage limit (3 > 2) | `B/I` | 400; no job saved | `addJobRejectsRequestOverTheUsageLimit` |
| `unitsRequested` | at the usage limit (2) | `B/V` | 201 | `addJobAcceptsRequestExactlyAtUsageLimit` |

### GET /jobs/{id}

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `{id}` | caller's job | `V` | 200 with status | `getJobStatusReturnsTheJob` |
| `{id}` | caller's job whose lease ended | B | 200 DONE; the freed resource goes to a waiting job | `expiredLeaseIsReportedDoneAndFreesTheResource` |
| `{id}` | does not exist | `I` | 404 | `getJobStatusOfUnknownJobIsNotFound` |
| `{id}` | another organization's job | `I` | 404 | `getJobStatusHidesOtherOrganizationsJobs` |
| path | `/jobs/queue` is not read as an id | `V` | 200 from the queue endpoint | `jobQueueEndpointIsNotShadowedByJobIdPath` |

### DELETE /jobs/{id}

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| `{id}` | done job | `V` | 200; its resource assignments are removed | `deleteJobRemovesDoneJobAndItsAssignments` |
| `{id}` | queued job | `V` | 200 with `deletedJobId`; removed | `deleteJobRemovesQueuedJob` |
| `{id}` | queued job that could now start | `V` | 200; removed without being started | `deleteQueuedJobThatCouldNowStartDeletesIt` |
| `{id}` | running job whose lease has ended | `V` | 200; removed | `deleteJobWithExpiredLeaseDeletesIt` |
| `{id}` | running job | `I` | 409; not removed | `deleteRunningJobIsConflict` |
| `{id}` | does not exist | `I` | 404 | `deleteUnknownJobIsNotFound` |
| `{id}` | another organization's job | `I` | 404; not removed | `deleteOtherOrganizationsJobIsNotFound` |

## JobQueueController

### GET /jobs/queue

| Input | Partition | Type | Expected | Tests |
|---|---|---|---|---|
| no filters | caller and another org each have a job | `V` | 200; only the caller's job, with summary counts | `jobQueueListsOnlyCallersJobs` |
| no filters | a queued job can start | `V` | 200; listed as RUNNING | `jobQueueStartsJobThatCanRunBeforeListingIt` |
| `limit` | zero | `B/I` | 400 | `jobQueueRejectsLimitZero` |
| `limit` | one | `B/V` | 200 | `jobQueueAcceptsLimitOne` |
| `status` + `resourceType` | lowercase values | `V` | 200; only matching jobs | `jobQueueAcceptsLowercaseFilters` |
| `status` | unknown value (`PAUSED`) | `I` | 400 | `jobQueueRejectsUnknownStatus` |
| `start`, `end` | end before start | `I` | 400 | `jobQueueRejectsWindowEndingBeforeStart` |
| `start`, `end` | identical start and end | B | 200 | `jobQueueAcceptsWindowSameStartAndEnd` |
| `status=queued` | job's only resource is held by a running job | `V` | 200; `blocked` with `RESOURCES_IN_USE` | `jobQueueFlagsJobWhoseOnlyResourceIsHeldByRunningJob` |
| `status=queued` | job is over the usage limit | `V` | 200; `blockedReason` `EXCEEDS_USAGE_LIMIT` | `ClientApiTest.loweringLimitKeepsRunningJobsAndHoldsNewOnes` |

## Multiple clients

These tests use two organizations with different API keys and check that
neither can see or change the other's data.

| Behavior | Tests |
|---|---|
| A new client gets its own key, which works on other endpoints | `ClientApiTest.issuedApiKeyAuthenticatesTheNewClient` |
| Organization names are unique across clients | `ClientApiTest.createClientRejectsDuplicateName` |
| A client can't change another client's resource | `ResourceApiTest.updateResourceOfAnotherOrganizationIsNotFound` |
| A client only lists its own resources | `ResourceApiTest.listResourcesReturnsOnlyCallersResourcesIncludingOffline`, `ResourceApiTest.listResourcesByAnotherOrganizationsIdIsNotFound` |
| A client can't delete another client's resource | `ResourceApiTest.deleteOtherOrganizationsResourceIsNotFound` |
| A job never runs on another client's resource | `JobApiTest.addJobDoesNotUseOfflineOrOtherOrganizationsResources` |
| A client can't read or delete another client's job | `JobApiTest.getJobStatusHidesOtherOrganizationsJobs`, `JobApiTest.deleteOtherOrganizationsJobIsNotFound` |
| A client's queue shows only its own jobs | `JobQueueApiTest.jobQueueListsOnlyCallersJobs` |

## Persistent data

These tests make a change in one request and check it in a later request.

| Behavior | Tests |
|---|---|
| A client created by `POST /clients` can then list resources | `ClientApiTest.issuedApiKeyAuthenticatesTheNewClient` |
| A limit change shows in `GET /resources` | `ClientApiTest.updateLimitsChangesOnlyTheGivenLimit` |
| A limit change applies to later `POST /jobs` and `GET /jobs/{id}` calls | `ClientApiTest.loweringLimitKeepsRunningJobsAndHoldsNewOnes`, `ClientApiTest.raisingLimitStartsWaitingJobsAtOnce`, `ClientApiTest.submittingJobUsesTheUpdatedLimit` |
| A queued job blocks a later limit change | `ClientApiTest.updateLimitsRejectsLimitBelowAQueuedJob` |
| A deleted resource is not listed afterwards | `ResourceApiTest.deletedResourceIsNoLongerListed` |
| A job created by `POST /jobs` can be read, and blocks later jobs | `JobApiTest.getJobStatusReturnsTheJob`, `JobApiTest.addJobStaysQueuedWhenNoResourceIsFree` |
| A job created by `POST /jobs` can be deleted | `JobApiTest.deleteJobRemovesQueuedJob`, `JobApiTest.deleteRunningJobIsConflict` |
