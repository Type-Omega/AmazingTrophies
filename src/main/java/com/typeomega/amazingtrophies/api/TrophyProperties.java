package com.typeomega.amazingtrophies.api;

import com.google.gson.JsonObject;
import javax.annotation.Nullable;

public final class TrophyProperties {
    private final JsonObject model;
    private String id;
    public TrophyProperties(@Nullable JsonObject model) { this.model = model == null ? null : model.deepCopy(); }
    @Nullable public JsonObject getModel() { return model == null ? null : model.deepCopy(); }
    public String getID() { return id; }
    public void setID(String id) { this.id = id; }
}
