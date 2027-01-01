# Configuration, release and operations

Read this when the feature adds a setting, a secret, an external supplier or a change in the way the application is released.

## Settings

Build once and use the same build in every environment: only the settings change. Group related settings in a typed `@ConfigurationProperties` class and validate them, so that a missing or absurd value stops the application at startup with a clear message. Give a default only if it is safe in production. List the required settings in the project's documentation, without their values.

The model name, its limits and its time limit are settings. A prompt is closer to code: keep it in the repository, reviewed and versioned.

## Secrets

Use the secret store of the platform the project already runs on. Each environment has its own secrets, with the fewest rights possible. Check how a secret is replaced without a long interruption, and who is warned if it leaks. A secret that reached the repository must be replaced, not just erased. Never write a secret's value in an answer.

## Container image

If the project is released as an image, check that:

- the versions of the base image and the tools are fixed, and updated regularly;
- the final image holds what is needed to run, not the build tools;
- the application runs without administrator rights;
- no secret is stored in an image layer;
- the memory limit is known to Java, and the application finishes current requests when it is asked to stop;
- each image can be traced back to its commit.

## Health

Keep two questions apart. Should the process be restarted? Can it receive requests now? A database or model outage must not restart every instance in a loop. Expose only the Actuator endpoints that are used, and protect them.

## What to watch

Use what the project already has, often Micrometer with the team's own tools. For each important journey, be able to answer:

- Does it work, how fast, and for how many requests does it fail?
- Which step is slow? Follow one identifier through the services and the model call.
- How much does the model cost today, and for which feature?
- Who did a sensitive action, and when? Keep this record apart from technical logs.

An alert must call for an action. Write next to it what to check first.

## Release

Before release, know how to turn the feature off, how to go back, and which number will show a problem. A new prompt or model is a release: compare it on the example questions, then open it to a few users first.
