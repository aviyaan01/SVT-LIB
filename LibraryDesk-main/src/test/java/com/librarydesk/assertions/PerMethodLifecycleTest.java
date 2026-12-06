package com.librarydesk.assertions;

import com.librarydesk.model.Book;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Proves JUnit 5 default {@code PER_METHOD} lifecycle semantics: static {@code @BeforeAll}/{@code @AfterAll}
 * and a brand-new test class instance created for each test method.
 */
@Tag("assertions")
@DisplayName("Stage 1: Default PER_METHOD Lifecycle Proof")
class PerMethodLifecycleTest {

    private static int totalInstancesCreated = 0;
    private static final Set<Integer> observedInstanceHashes = new HashSet<>();
    private int perInstanceCounter = 0;

    PerMethodLifecycleTest() {
        totalInstancesCreated++;
        int hash = System.identityHashCode(this);
        observedInstanceHashes.add(hash);
        System.out.println("[PER_METHOD] Constructor called -> totalInstancesCreated=" + totalInstancesCreated
                + " (instance hash=" + hash + ")");
    }

    @BeforeAll
    static void logBeforeAll() {
        // VIVA: Under default PER_METHOD lifecycle, @BeforeAll and @AfterAll must be static because no test instance exists yet.
        System.out.println("[PER_METHOD] @BeforeAll (static) - starting PER_METHOD lifecycle suite");
    }

    @BeforeEach
    void logBeforeEach() {
        System.out.println("[PER_METHOD] @BeforeEach on instance hash=" + System.identityHashCode(this));
    }

    @Test
    @DisplayName("First test sees perInstanceCounter start at 0 and reach 1")
    void perMethodLifecycle_firstBookTest_startsWithFreshCounter() {
        Book cleanCode = new Book("Clean Code", "Robert C. Martin", "978-0132350884", 4);

        perInstanceCounter++;
        assertEquals("Clean Code", cleanCode.getTitle());
        assertEquals(1, perInstanceCounter);
    }

    @Test
    @DisplayName("Second test runs on a separate instance and also sees perInstanceCounter equal 1")
    void perMethodLifecycle_secondBookTest_getsNewInstanceWithCounterReset() {
        Book effectiveJava = new Book("Effective Java", "Joshua Bloch", "978-0134685991", 2);

        perInstanceCounter++;
        assertEquals("Effective Java", effectiveJava.getTitle());
        assertEquals(1, perInstanceCounter);
    }

    @AfterAll
    static void logTotalInstancesCreated() {
        System.out.println("[PER_METHOD] @AfterAll (static) -> total instances created = " + totalInstancesCreated);
        assertEquals(2, totalInstancesCreated);
        assertEquals(2, observedInstanceHashes.size());
    }
}
