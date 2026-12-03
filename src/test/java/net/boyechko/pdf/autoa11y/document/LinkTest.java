// SPDX-FileCopyrightText: 2026 Richard Boyechko <code@boyechko.net>
// SPDX-License-Identifier: AGPL-3.0-or-later
package net.boyechko.pdf.autoa11y.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LinkTest {

    @Test
    void nullIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri(null));
    }

    @Test
    void blankStringIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri(""));
        assertFalse(Link.isValidLinkUri("   "));
    }

    @Test
    void stringWithoutSchemeIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("example.com"));
    }

    @Test
    void nonHttpSchemeIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("ftp://example.com"));
        assertFalse(Link.isValidLinkUri("file:///etc/hosts"));
    }

    @Test
    void missingHostIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("https://"));
    }

    @Test
    void hostWithoutDotIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("https://localhost"));
        assertFalse(Link.isValidLinkUri("https://example"));
    }

    @Test
    void numericTldIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("https://practice.10"));
        assertFalse(Link.isValidLinkUri("https://foo.1"));
    }

    @Test
    void singleCharacterTldIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("https://example.c"));
    }

    @Test
    void mixedAlphanumericTldIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("https://foo.c0m"));
    }

    @Test
    void syntacticallyInvalidUriIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("https://exa mple.com"));
        assertFalse(Link.isValidLinkUri("http://[not a uri"));
    }

    @Test
    void basicHttpsUrlIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("https://example.com"));
    }

    @Test
    void basicHttpUrlIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("http://example.com"));
    }

    @Test
    void uppercaseSchemeIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("HTTPS://example.com"));
    }

    @Test
    void urlWithPathAndQueryIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("https://example.com/path?q=1&r=2"));
    }

    @Test
    void urlWithPortIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("https://example.com:8080/path"));
    }

    @Test
    void multiLabelHostIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("https://sub.example.co.uk"));
    }

    @Test
    void mailtoWithPlausibleAddressIsValidLinkUri() {
        assertTrue(Link.isValidLinkUri("mailto:user@example.com"));
        assertTrue(Link.isValidLinkUri("MAILTO:first.last@sub.example.edu"));
    }

    @Test
    void mailtoWithMalformedAddressIsNotValidLinkUri() {
        assertFalse(Link.isValidLinkUri("mailto:"));
        assertFalse(Link.isValidLinkUri("mailto:user"));
        assertFalse(Link.isValidLinkUri("mailto:@example.com"));
        assertFalse(Link.isValidLinkUri("mailto:user@example"));
        assertFalse(Link.isValidLinkUri("mailto:user@example.c"));
    }

    @Test
    void spaceIsPercentEncoded() {
        assertEquals(
                "https://example.edu/course/#/courses/B%20ACCT510",
                Link.encodeIllegalUriChars("https://example.edu/course/#/courses/B ACCT510"));
    }

    @Test
    void existingPercentEscapesAreLeftAlone() {
        String uri = "https://example.edu/a%20b?q=1&r=%2F#frag";
        assertEquals(uri, Link.encodeIllegalUriChars(uri));
    }

    @Test
    void nonAsciiIsPercentEncodedAsUtf8() {
        assertEquals(
                "https://example.edu/caf%C3%A9",
                Link.encodeIllegalUriChars("https://example.edu/caf\u00e9"));
    }
}
