package com.librarydesk.assertions;

import com.librarydesk.model.Book;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves JUnit 5 {@code PER_CLASS} lifecycle semantics: non-static {@code @BeforeAll}/{@code @AfterAll},
 * single shared test class instance across ordered tests, and fresh fixture reset by {@code @BeforeEach}.
 */
@Tag("assertions")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("Stage 1: PER_CLASS Lifecycle Hook Order")
class PerClassLifecycleTest {

    private Book sharedCatalogBook;
    private boolean beforeAllExecuted = false;
    private int beforeAllInstanceHash;
    private int testsExecutedOnSameInstance = 0;

    @BeforeAll
    void setUpOnceBeforeAllTests() {
        // VIVA: Under Lifecycle.PER_CLASS, @BeforeAll and @AfterAll can be non-static instance methods.
        beforeAllExecuted = true;
        beforeAllInstanceHash = System.identityHashCode(this);
        System.out.println("[PER_CLASS] 1. @BeforeAll - runs once before all tests (instance hash="
                + beforeAllInstanceHash + ")");
    }

    @BeforeEach
    void setUpBeforeEachTest() {
        System.out.println("[PER_CLASS] 2. @BeforeEach - preparing fresh Book fixture");
        sharedCatalogBook = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 3);
    }

    @Test
    @Order(1)
    @DisplayName("First test sees fresh Book fixture, verifies shared instance hash, then mutates fixture")
    void lifecycleBook_firstTest_startsWithFreshCopiesAndIncrementsSharedCounter() {
        System.out.println("[PER_CLASS] 3a. @Test 1 running (instance hash=" + System.identityHashCode(this) + ")");
        testsExecutedOnSameInstance++;
        assertTrue(beforeAllExecuted);
        assertEquals(beforeAllInstanceHash, System.identityHashCode(this));
        assertEquals(1, testsExecutedOnSameInstance);
        assertEquals("Clean Code", sharedCatalogBook.getTitle());
        assertEquals(3, sharedCatalogBook.getCopiesAvailable());

        sharedCatalogBook.setCopiesAvailable(0);
        sharedCatalogBook.setTitle("Mutated Title");
    }

    @Test
    @Order(2)
    @DisplayName("BeforeEach resets Book fixture even though PER_CLASS reuses the same test instance")
    void lifecycleBook_secondTest_receivesResetBookFixtureOnSameInstance() {
        System.out.println("[PER_CLASS] 3b. @Test 2 running (instance hash=" + System.identityHashCode(this) + ")");
        testsExecutedOnSameInstance++;
        assertTrue(beforeAllExecuted);
        assertEquals(beforeAllInstanceHash, System.identityHashCode(this));
        assertEquals(2, testsExecutedOnSameInstance);
        assertEquals("Clean Code", sharedCatalogBook.getTitle());
        assertEquals(3, sharedCatalogBook.getCopiesAvailable());
    }

    @AfterEach
    void cleanUpAfterEachTest() {
        System.out.println("[PER_CLASS] 4. @AfterEach - clearing Book fixture reference");
        sharedCatalogBook = null;
    }

    @AfterAll
    void tearDownOnceAfterAllTests() {
        System.out.println("[PER_CLASS] 5. @AfterAll - total tests run on this single instance: "
                + testsExecutedOnSameInstance);
    }
}
