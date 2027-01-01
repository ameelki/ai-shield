# One application, several topics

Read this when the project ships as a single application.

## Draw the boundaries

Name each module after something the business does, such as orders or invoices. A good module can be explained in one sentence and changed without editing the others. If two modules always change together, they are probably one.

For each module, settle three points:

- **What it offers:** a small Java interface and the types it returns. Everything else stays package-private when Java allows it.
- **What it owns:** its tables. Another module asks for the data instead of reading or joining them.
- **What it announces:** events for facts that others may react to, such as "order cancelled".

Use a direct call when the caller needs the answer to continue. Use an event when it does not. An event handled after the transaction can be lost if the application stops: if losing it matters, store it in the same transaction and process it from there.

## Keep the boundaries

Boundaries that nobody checks disappear. Propose an automatic test of the dependencies between modules, with the tool the project already has. Spring Modulith and ArchUnit are two options to discuss with the user.

Warning signs: a cycle between modules, a shared module that keeps growing, an entity used everywhere, a module that needs half of the others to be tested.

## Where AI fits

Give the model client, the prompts and the document index one owner module. Business modules ask for a result in their own words and do not know which supplier is used. Each AI tool belongs to the module that owns the data it touches.

## Before splitting into services

Splitting is worth its cost when a part needs its own scaling, release pace or team, or must be isolated for security. Untidy code is not a reason: tidy the module first.
