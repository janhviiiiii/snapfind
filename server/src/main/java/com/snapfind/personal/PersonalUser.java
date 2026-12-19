package com.snapfind.personal;

import com.snapfind.add.Allowance;
import com.snapfind.store.Who;
import com.snapfind.snap.Snap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Personal mode has one library, and your own disk is the only limit. */
@Component
@Profile("!accounts")
class PersonalUser implements Who, Allowance {
    @Override
    public String owner() {
        return Snap.LOCAL;
    }

    @Override
    public String problem(String owner, long bytes) {
        return null;
    }
}
