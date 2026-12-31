package net.programmierecke.radiodroid2.favouritelist;

/** Why a call for a favourite list did not work. */
public final class FavouriteListException extends Exception {
    public enum Reason {
        /**
         * A server did not answer or answered with something unexpected, so it is not known
         * whether the servers have the list. Nothing was written. Try again later.
         */
        UNREACHABLE,
        /** The text is not a link of a list: it has no "list=" with 64 hex characters after the "#". */
        INVALID_LINK,
        /** The text is not what {@link FavouriteList#save} returned. */
        INVALID_SAVED,
        /**
         * The bytes of the server are not an envelope of this list: the format or the signature
         * is wrong, they belong to another list, or they can not be decrypted with the seed.
         */
        UNREADABLE,
        /** No server knows the list of this link. A list reaches the other servers some minutes after it was written. */
        NOT_FOUND,
        /** No server offers favourite lists. */
        NOT_AVAILABLE,
        /** The list is larger than the server takes. */
        TOO_LARGE,
        /** The server takes no more writes for now, see the message of the server. */
        LIMIT,
        /** The server takes no more new lists, today or at all. Lists that exist still work. */
        FULL,
        /** The server did not take what was sent. Mostly the clock of the device is off by more than a day. */
        REFUSED,
        /** Other devices wrote the list again and again while this one tried to. Try again. */
        BUSY
    }

    public final Reason reason;

    FavouriteListException(Reason reason, String message) {
        super(message == null || message.isEmpty() ? reason.name() : reason.name() + ": " + message);
        this.reason = reason;
    }

    FavouriteListException(Reason reason) {
        this(reason, null);
    }
}
