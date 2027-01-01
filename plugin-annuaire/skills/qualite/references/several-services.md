# Several services

Read this when the project runs as several applications that talk over a network.

## Who owns what

One service decides about a given piece of data, and only that service writes it. The others call it, or keep a read-only copy fed by its events. With a copy, say how old it may be and how to rebuild it.

Two services that must always be released together share a boundary problem. Report it before adding code on top.

## Choose how they talk

| Need | Choice |
| --- | --- |
| The user waits for the answer | Direct call with a short time limit |
| The work can finish later | Message, with a status the user can read |
| Several services react to one fact | Event published by the owner |

Long chains of direct calls add up delays and failures. Look for a shorter path.

## Survive failures

- Give each call less time than its caller has left.
- Retry a few times at most, with growing and random pauses, and only for an action that can be repeated.
- Stop calling a service that keeps failing, and try again later.
- Separate resources, so that a slow supplier, such as a model, does not block the other requests.
- Expect a message to arrive twice, late or out of order. Put a message that always fails aside, where someone will see it.
- To change data and publish an event together, save both in one local transaction and send the event afterwards.
- For an operation across services, write down how each step is undone.

## Change a contract

Add fields rather than changing their meaning. Readers ignore fields they do not know. Before removing something, find who still uses it and give a date. Check the contract automatically on both sides.

## Identity between services

Each service proves who it is, and receives only the rights it needs. Being on the internal network is not proof. When a service acts for a user, pass on the user's identity and check the rights again at the service that owns the data. An AI agent must not gain more rights than its user by going through another service.
