package com.nettyproxy.socks5.config;

/**
 * Thrown when the user requests help ({@code -h} / {@code --help}) so the process can exit 0 without parsing.
 */
public final class HelpRequestedException extends RuntimeException {

    public HelpRequestedException() {
        super();
    }
}
