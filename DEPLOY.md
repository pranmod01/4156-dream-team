## Cloud Deployment on GCP
This service was deployed on Google Cloud Platform using Cloud Run and a connected Cloud SQL instance running PostgreSQL. Google Cloud's Buildpacks create a container image of the service, following `project.toml` which pins each build to Java 17. The Cloud SQL Java Connector allows the Java image to securely connect to the deployed database. 

As of December 2026, API requests can be sent to https://resource-allocator-869898224303.us-east4.run.app.

For more information, see [DEPLOY.md](pom.xml)

### Deploying Container Images Using Buildpacks

```
gcloud run deploy resource-allocator --source . \
--allow-unauthenticated \
--add-cloudsql-instances=cs4156-rsrc-allocator:us-east4:resource-allocator-db \
--set-env-vars="DB_URL=jdbc:postgresql:///resource_allocator_db?cloudSqlInstance=cs4156-rsrc-allocator:us-east4:resource-allocator-db&socketFactory=com.google.cloud.sql.postgres.SocketFactory,DB_USER=resource_allocator" \
--set-secrets="DB_PASSWORD=DB_PASSWORD:latest"
```


### Continuous Deployment
CD was not implemented for this project. However, instructions for setting up CD can be found at https://docs.cloud.google.com/run/docs/continuous-deployment.

The link provides instructions for using Cloud Build, setting up a trigger on a branch of a Github repo to deploy a new image.