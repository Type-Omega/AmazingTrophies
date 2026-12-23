package com.typeomega.amazingtrophies.api;

import com.google.gson.JsonObject;
import javax.annotation.Nullable;

public final class AchievementProperties {
    private final int x, y;
    private final ItemDefinition icon;
    private final String page, parent;
    private final boolean special;
    private String id;

    private AchievementProperties(Builder b) {
        x = b.x; y = b.y; icon = b.icon; page = b.page; parent = b.parent; special = b.special;
    }

    public String getID() { return id; }
    public void setID(String id) { this.id = id; }
    public int getX() { return x; }
    public int getY() { return y; }
    public ItemDefinition getIcon() { return icon; }
    @Nullable public String getPage() { return page; }
    @Nullable public String getParent() { return parent; }
    public boolean isSpecial() { return special; }

    public JsonObject toDefinition() {
        JsonObject json = new JsonObject();
        json.addProperty("id", id); json.addProperty("x", x); json.addProperty("y", y);
        if (page != null) json.addProperty("page", page);
        if (parent != null) json.addProperty("parent", parent);
        json.addProperty("isSpecial", special);
        JsonObject item = new JsonObject();
        item.addProperty("registryName", icon.getRegistryName()); item.addProperty("meta", icon.getMeta());
        if (icon.getNbt() != null) item.addProperty("nbt", icon.getNbt());
        json.add("icon", item);
        return json;
    }

    public static AchievementProperties fromDefinition(JsonObject json) {
        JsonObject item = json.getAsJsonObject("icon");
        Builder builder = new Builder(json.get("x").getAsInt(), json.get("y").getAsInt(),
                new ItemDefinition(item.get("registryName").getAsString(),
                        item.has("meta") ? item.get("meta").getAsInt() : 0,
                        string(item,"nbt")));
        builder.setPage(string(json, "page")).setParent(string(json, "parent"));
        if (json.has("isSpecial")) builder.setSpecial(json.get("isSpecial").getAsBoolean());
        AchievementProperties result = builder.build();
        result.setID(string(json, "id"));
        return result;
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
    }

    public static final class Builder {
        private final int x,y;
        private final ItemDefinition icon;
        private String page,parent;
        private boolean special;

        public Builder(int x, int y, ItemDefinition icon) { this.x=x; this.y=y; this.icon=icon; }
        public Builder setPage(@Nullable String page) { this.page=page; return this; }
        public Builder setParent(@Nullable String parent) { this.parent=parent; return this; }
        public Builder setSpecial() { return setSpecial(true); }
        public Builder setSpecial(boolean special) { this.special=special; return this; }
        public AchievementProperties build() { return new AchievementProperties(this); }
    }
}
