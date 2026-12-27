package dk.matti.nolimit;

final class Access {
    static boolean canAdd(boolean dedicated, boolean owner, boolean operator) {
        return operator || (!dedicated && owner);
    }
}
