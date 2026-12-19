package com.snapfind.store;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** The usual case: everything stays on this computer's own disk. */
@Component
@ConditionalOnProperty(name = "snapfind.cloud.on", havingValue = "false", matchIfMissing = true)
class AllHere implements Keeper, Arrivals {}
