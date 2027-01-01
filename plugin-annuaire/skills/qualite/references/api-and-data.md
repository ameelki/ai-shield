# API and data

Read this when the feature adds or changes an endpoint, a query or a table.

## Endpoint

Settle these points before coding:

- **Name and meaning:** what the resource is, and which method reads or changes it.
- **Lists:** a maximum page size set by the server, a stable order, and only the filters that are needed.
- **Repeated writes:** what happens if the client sends the same request twice.
- **Outside users:** how a future breaking change will be announced and versioned.
- **Documentation:** description, example, possible errors and required role. Generate it from the code if the project does so.

An AI answer can take a long time. Choose between streaming, and a job with a status to read. Mark text written by a model as such in the contract.

## Errors

Use one format everywhere. A client needs a stable code to react to, a clear sentence, and an identifier to give to support. Tell apart a wrong request, a refused right, a conflict with the current state and a failure on the server. An unexpected error returns a general message, and the details go to the logs under the same identifier.

## Queries

Count the queries a page triggers: a list that runs one query per row will slow down in production. Load only the needed columns for a list. Read the execution plan of important queries on a realistic volume, and add an index for a query that exists.

## Schema changes

Every change goes through a versioned migration, reviewed like code, and never edited once it has run. Hibernate may check the schema in production, not change it. Put simple truths in the database too: required, unique, existing reference.

To change something in use without stopping the service:

1. Add the new form and keep the old one.
2. Write to both, and copy the existing data in small batches.
3. Read from the new form, and check.
4. Remove the old form in a later release.

Say how long a migration may lock a table, and how to go back. Data that is deleted does not come back with the code: plan a backup that has been tested.

For a vector index, keep the source document, the access rights and the embedding model version with each entry. Filter by rights in the query, before the text reaches the model.
