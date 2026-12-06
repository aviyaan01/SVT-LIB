1. Constructor injection lets unit tests pass a Mockito mock of `LibraryRepository` directly into `LibraryService`, isolating business logic from disk I/O and JSON file state.
2. Tests run faster and stay deterministic because they do not create, mutate, or depend on real files in the filesystem.
3. Edge cases such as persistence failures (`IOException` during `save()`) become trivial to simulate with stubs to verify rollback behaviour.
4. Dependencies are explicit in the constructor signature, preventing hidden coupling and making the class usable as a plain Java object without starting a Spring context.
5. Production wiring stays clean because Spring uses the single `@Autowired` constructor while tests freely call the repository-injecting constructor.
