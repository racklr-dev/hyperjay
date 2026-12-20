JOLT ?= /home/jm/.local/bin/jolt
SPEC_DIR := spec

.PHONY: spec check test ci deps clean

# Run the BDD spec (Gherkin feature files -> step definitions).
spec:
	$(JOLT) run -m jolt.hyperjay.bdd.run $(SPEC_DIR)

# Run writ laws + clojure.test vars named by @covered-by-writ / @covered-by-test.
check:
	$(JOLT) -M:check

# The existing unit/integration tests.
test:
	$(JOLT) run test/geometry_test.clj
	$(JOLT) run test/jolt/hyperjay/gl_matrix_test.clj
	$(JOLT) run test/jolt/hyperjay/render_test.clj
	$(JOLT) run test/jolt/hyperjay/create_vm_epic_test.clj

shots:
	HYPERJAY_SHOTS=1 $(JOLT) run test/jolt/hyperjay/screen_shots.clj

# Full gate: unit tests then the spec.
ci: test spec

deps:
	@echo "hyperjay deps are pinned in deps.edn (glimmer-cui is :local/root — build its native lib first)"

clean:
	rm -rf target
