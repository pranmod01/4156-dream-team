# Cloud Deployment on GCP
This service was deployed on Google Cloud Platform using Cloud Run and a connected Cloud SQL instance running PostgreSQL. Google Cloud's Buildpacks create a container image of the service, following `project.toml` which pins each build to Java 17. The Cloud SQL Java Connector allows the Java image to securely connect to the deployed database. 

As of December 2026, API requests can be sent to https://resource-allocator-869898224303.us-east4.run.app.



## Setting Up the Project
Deploying this service on GCP requires a Google Cloud account. Create a project from the console at https://console.cloud.google.com/ and link a billing account for the project. In the example steps, the project ID will be `cs4156-rsrc-allocator`. Later steps will also require you to enable several APIs, including Compute Engine API, Cloud SQL Admin API, and Cloud Run API.



## Setting Up Cloud Database
The deployed service will access a database hosted with Cloud SQL. The steps to set up the database accessible through a public IP are based on the guide at https://docs.cloud.google.com/sql/docs/postgres/connect-instance-cloud-run#console_1. 

### Creating the Cloud SQL Instance
1. Navigate from the console to the Cloud SQL Instances page
2. Click on **Create instance**, select **New instance**, and **PostgreSQL**
3. Select Enterprise edition
4. Set the instance ID to `resource-allocator-db` or any other desired name. Set the password for the postgres superuser and save this for later.
5. In the **Choose region and zonal availability**, select **Single zone** in the same region that you will use for the service.
6. Expand the **Machine configuration** section to adjust as needed.
7. Under connections, leave **Public IP** checked. The socket connector will handle the connection to the database over public IP.

### Create the Database and User
The steps below mirror the steps taken in [setup-db.sh](../scripts/setup-db.sh). The database password will be stored in the project's secrets manager.

1. On the GCP console, open the Cloud SQL instance that was just created.
2. Under the Databases tab, create a database with the name `resource_allocator_db`.
3. Under the Users tab, create a user account with the name `resource_allocator` and a chosen password. 
4. From the console, select **Security**, **Secret Manager**, and **Create secret**. 
    - Save the name as `db_password` with the value as the password.

### Granting IAM Roles
Cloud Run will run the service using the default Compute Engine service account as its identity: `PROJECT_ID-compute@developer.gserviceaccount.com`. This service account needs permission to access Cloud SQL and the project Secret Manager.

1. From the console, select **IAM and Admin** and **IAM**. 
2. Find the role for the default service account, click the pencil icon to edit its roles.
3. Click on **Add another role**, search for **Cloud SQL Client**, and select it.
4. Click on **Add another role**, search for **Secret Manager Secret Accessor**, and select it.
5. Click **Save**.

Finally, under the instance's **Overview** page, note the **Connection name** which looks like `PROJECT_ID:us-east4:resource-allocator-db`. This will be saved as an environment variable to access the database.

Note: The Cloud SQL instance bills continuously as it is running. If the service is not being used, you can stop the instance to suspend compute charges, though storage charges may still apply.



## Deploying Container Images Using Buildpacks
We used Cloud Run and Buildpacks to build a container image and deploy it. The steps to set this up are found at https://docs.cloud.google.com/run/docs/quickstarts/build-and-deploy/deploy-java-service#local-shell.

1. Install the gcloud CLI (see https://docs.cloud.google.com/sdk/docs/install).
2. Initialize the gcloud CLI (see https://docs.cloud.google.com/sdk/docs/initialize).
3. Set the default project using  `gcloud config set project PROJECT_ID` in the terminal.
4. The default port for this service is port 8080 in [application.yaml](../src/main/resources/application.yaml). The Java version is pinned to 17 in [project.toml](../project.toml).
5. The socket factory dependency in [pom.xml](../pom.xml) allows the service to connect to the database without an allowlist.
6. The [.gcloudignore](../.gcloudignore) will keep the specified files out of the upload.
7. Deploy the application with the following flags to set the initial environment variables. 
    - Future deployments will maintain these environment variables unless explicitly changed.

```
gcloud run deploy resource-allocator --source . \
--allow-unauthenticated \
--add-cloudsql-instances=cs4156-rsrc-allocator:us-east4:resource-allocator-db \
--set-env-vars="DB_URL=jdbc:postgresql:///resource_allocator_db?cloudSqlInstance=cs4156-rsrc-allocator:us-east4:resource-allocator-db&socketFactory=com.google.cloud.sql.postgres.SocketFactory,DB_USER=resource_allocator" \
--set-secrets="DB_PASSWORD=db_password:latest"
```

## Deploying Subsequent Changes
After initial setup and configuration, future versions can be deployed by running

```
gcloud run deploy resource-allocator --source .
```

from the project root. Previously configured secrets, database connections, and environment variables will be retained.


## Continuous Deployment
CD was not implemented for this project. However, instructions for setting up CD can be found at https://docs.cloud.google.com/run/docs/continuous-deployment.

The link provides instructions for using Cloud Build, setting up a trigger on a branch of a Github repo to deploy a new image.
