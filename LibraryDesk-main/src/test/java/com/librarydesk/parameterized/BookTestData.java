package com.librarydesk.parameterized;

import com.librarydesk.model.Book;
import org.junit.jupiter.params.provider.Arguments;

import java.util.stream.Stream;

/**
 * External {@code @MethodSource} test-data provider referenced via {@code "package.ClassName#methodName"}.
 */
public final class BookTestData {

    private BookTestData() {
    }

    // VIVA: @MethodSource can reference a static factory method in another class using "package.ClassName#methodName".
    public static Stream<Arguments> externalBookCases() {
        return Stream.of(
                Arguments.of(
                        "valid book with positive copies",
                        new Book("Test Driven Development", "Kent Beck", "978-0321146533", 4),
                        true
                ),
                Arguments.of(
                        "valid book with zero copies and padded fields",
                        new Book("  Domain-Driven Design  ", "  Eric Evans  ", "  978-0321125217  ", 0),
                        true
                ),
                Arguments.of(
                        "invalid book with blank title",
                        new Book("   ", "Robert C. Martin", "978-0132350884", 2),
                        false
                ),
                Arguments.of(
                        "invalid book with blank author",
                        new Book("Clean Code", "   ", "978-0132350884", 2),
                        false
                ),
                Arguments.of(
                        "invalid book with negative copies",
                        new Book("Clean Code", "Robert C. Martin", "978-0132350884", -2),
                        false
                )
        );
    }
}
