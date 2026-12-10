package com.thatguycy.worlddynamicsengine.manager.organization;

import com.thatguycy.worlddynamicsengine.model.war.WarReason;

/** The organization approves the request; the application still validates current war rules. */
public record ApprovedWarRequest(String declarer, String target, WarReason reason,
                                 String goalTown, String goalOrganization) {}
