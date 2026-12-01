package view.stage;

import java.util.Arrays;

/**
 * The physical layer: everything that lies still on the table, composited
 * over the plate in the painter's order of the manifest. Each frame the table
 * state is turned into a short list of drawing steps; comparing that list
 * with the previous frame's tells which rectangles of the cached room have
 * to be composed again, and {@link #compose} replays the list inside any
 * rectangle.
 *
 * <p>Cards that are in motion are left out here; {@link MotionLayer} draws
 * them, including the cross-fade into the settled sprite.
 */
final class PhysicalLayer {
    private static final int OVER_SPRITE = 0;
    private static final int OVER_CARD = 1;
    private static final int ADD_LIGHT = 2;
    private static final int ADD_PATCH = 3;
    private static final int LERP_SPRITES = 4;
    private static final int INITIAL_STEPS = 256;
    private static final int ROOM = 3;
    private static final float OPAQUE = 1f;
    private static final float NEGLIGIBLE = 1e-6f;

    private final StagePack pack;
    private final float[] plate;
    private final float[] linear;
    private final float[] unit;
    private final float[] keep;
    private final int width;
    private final LitCard[] litCards;
    private final String[] litIds;
    private Steps current = new Steps();
    private Steps previous = new Steps();

    PhysicalLayer(StagePack pack) {
        this.pack = pack;
        this.plate = pack.plate();
        this.linear = pack.linear8();
        this.unit = ColorMath.unitTable8();
        this.keep = ColorMath.keepTable8();
        this.width = pack.width();
        this.litCards = new LitCard[pack.slotCount()];
        this.litIds = new String[pack.slotCount()];
    }

    /**
     * The relit card that lies (or is about to lie) face up in a slot.
     *
     * @param slot the slot index
     * @param cardId the face id
     * @return the relit card, cached while the slot keeps the card
     */
    LitCard litCard(int slot, String cardId) {
        if (this.litCards[slot] == null || !cardId.equals(this.litIds[slot])) {
            this.litCards[slot] = this.pack.litCard(slot, cardId);
            this.litIds[slot] = cardId;
        }
        return this.litCards[slot];
    }

    /**
     * Turns a table state into this frame's drawing steps.
     *
     * @param state the table state
     * @param spill the lamps of the standing apparitions: strength and kind per slot
     */
    void build(FrameState state, SpillLamps spill) {
        Steps swap = this.previous;
        this.previous = this.current;
        this.current = swap;
        Steps steps = this.current;
        steps.count = 0;
        double time = state.clock();
        // Step 1 of the painter's order: the light of every standing apparition's lamp on the bare table.
        for (int lamp = 0; lamp < spill.count(); lamp++) {
            if (spill.strength(lamp) > 0) {
                steps.add(ADD_LIGHT, this.pack.lamp(lamp, spill.kind(lamp)), null, (float) spill.strength(lamp));
            }
        }
        // Step 2: the sprite groups, each followed by what the standing lamps add on that object.
        for (int position = 0; position < this.pack.orderCount(); position++) {
            int index = this.pack.orderIndex(position);
            switch (this.pack.orderKind(position)) {
                case PaintOrder.SLOT:
                    buildSlot(steps, state, index, spill);
                    break;
                case PaintOrder.BUTTON:
                    buildButton(steps, state, index, spill, time);
                    break;
                default:
                    buildSpot(steps, state, index, spill, time);
                    break;
            }
        }
    }

    private void buildSlot(Steps steps, FrameState state, int slot, SpillLamps spill) {
        String card = state.card(slot);
        if (card == null || state.motion(slot) != FrameState.MOTION_NONE) {
            return;
        }
        if (state.isFaceUp(slot) && this.pack.isFace(card)) {
            LitCard lit = litCard(slot, card);
            steps.add(OVER_CARD, lit, null, OPAQUE);
            for (int lamp = 0; lamp < spill.count(); lamp++) {
                if (spill.strength(lamp) > 0) {
                    Patch light = lit.spill(lamp, spill.kind(lamp));
                    if (light != null) {
                        steps.add(ADD_PATCH, light, null, (float) spill.strength(lamp));
                    }
                }
            }
        }
        else {
            steps.add(OVER_SPRITE, this.pack.slotDown(slot), null, OPAQUE);
            for (int lamp = 0; lamp < spill.count(); lamp++) {
                if (spill.strength(lamp) > 0) {
                    LightLayer light = this.pack.slotSpillDown(slot, lamp, spill.kind(lamp));
                    if (light != null) {
                        steps.add(ADD_LIGHT, light, null, (float) spill.strength(lamp));
                    }
                }
            }
        }
    }

    private void buildButton(Steps steps, FrameState state, int who, SpillLamps spill, double time) {
        float weight = (float) state.dealerWeightAt(who, time);
        if (weight <= NEGLIGIBLE) {
            return;
        }
        steps.add(OVER_SPRITE, this.pack.button(who), null, Math.min(OPAQUE, weight));
        for (int slot = 0; slot < spill.count(); slot++) {
            if (spill.strength(slot) > 0) {
                LightLayer layer = this.pack.buttonSpill(who, slot, spill.kind(slot));
                if (layer != null) {
                    steps.add(ADD_LIGHT, layer, null, (float) spill.strength(slot) * weight);
                }
            }
        }
    }

    private void buildSpot(Steps steps, FrameState state, int spot, SpillLamps spill, double time) {
        float blend = (float) state.columnsBlendAt(spot, time);
        for (int column = 0; column < this.pack.columnCount(); column++) {
            int after = state.column(spot, column);
            int before = blend >= OPAQUE ? after : state.columnFrom(spot, column);
            if (before == after) {
                if (after > 0) {
                    steps.add(OVER_SPRITE, this.pack.chip(spot, column, after), null, OPAQUE);
                    addChipSpill(steps, spot, column, after, spill, OPAQUE);
                }
            }
            else {
                Sprite old = before > 0 ? this.pack.chip(spot, column, before) : null;
                Sprite next = after > 0 ? this.pack.chip(spot, column, after) : null;
                steps.add(LERP_SPRITES, old, next, blend);
                if (before > 0) {
                    addChipSpill(steps, spot, column, before, spill, 1f - blend);
                }
                if (after > 0) {
                    addChipSpill(steps, spot, column, after, spill, blend);
                }
            }
        }
    }

    private void addChipSpill(Steps steps, int spot, int column, int count, SpillLamps spill, float weight) {
        if (weight <= NEGLIGIBLE) {
            return;
        }
        for (int slot = 0; slot < spill.count(); slot++) {
            if (spill.strength(slot) > 0) {
                LightLayer layer = this.pack.chipSpill(spot, column, count, slot, spill.kind(slot));
                if (layer != null) {
                    steps.add(ADD_LIGHT, layer, null, (float) spill.strength(slot) * weight);
                }
            }
        }
    }

    /**
     * Marks the rectangles in which this frame's steps differ from the
     * previous frame's: there the cached room is stale.
     *
     * @param mask receives the rectangles
     */
    void markChanges(TileMask mask) {
        markMissing(this.current, this.previous, mask);
        markMissing(this.previous, this.current, mask);
    }

    /** Forgets the previous frame, so that the next comparison marks every step. */
    void forget() {
        this.previous.count = 0;
        this.current.count = 0;
    }

    private static void markMissing(Steps steps, Steps other, TileMask mask) {
        for (int i = 0; i < steps.count; i++) {
            boolean found = false;
            for (int j = 0; j < other.count && !found; j++) {
                found = steps.kind[i] == other.kind[j] && steps.first[i] == other.first[j]
                        && steps.second[i] == other.second[j] && steps.weight[i] == other.weight[j];
            }
            if (!found) {
                steps.mark(i, mask);
            }
        }
    }

    /**
     * Composes the room inside a rectangle: the plate, then this frame's
     * steps. Safe to call from several threads for rectangles that do not overlap.
     *
     * @param room the linear room buffer, three values per pixel
     * @param x0 left column, inclusive
     * @param y0 top row, inclusive
     * @param x1 right column, exclusive
     * @param y1 bottom row, exclusive
     */
    void compose(float[] room, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) {
            int offset = ROOM * (y * this.width + x0);
            System.arraycopy(this.plate, offset, room, offset, ROOM * (x1 - x0));
        }
        Steps steps = this.current;
        for (int i = 0; i < steps.count; i++) {
            switch (steps.kind[i]) {
                case OVER_SPRITE:
                    overSprite(room, (Sprite) steps.first[i], steps.weight[i], x0, y0, x1, y1);
                    break;
                case OVER_CARD:
                    overCard(room, (LitCard) steps.first[i], x0, y0, x1, y1);
                    break;
                case ADD_LIGHT:
                    addLight(room, (LightLayer) steps.first[i], steps.weight[i], x0, y0, x1, y1);
                    break;
                case ADD_PATCH:
                    addPatch(room, (Patch) steps.first[i], steps.weight[i], x0, y0, x1, y1);
                    break;
                default:
                    lerpSprites(room, (Sprite) steps.first[i], (Sprite) steps.second[i], steps.weight[i],
                            x0, y0, x1, y1);
                    break;
            }
        }
    }

    /** dst = weight * src + dst * (1 - weight * alpha), premultiplied, in linear light. */
    private void overSprite(float[] room, Sprite sprite, float weight, int x0, int y0, int x1, int y1) {
        int left = Math.max(x0, sprite.x());
        int right = Math.min(x1, sprite.x() + sprite.width());
        int top = Math.max(y0, sprite.y());
        int bottom = Math.min(y1, sprite.y() + sprite.height());
        if (left >= right || top >= bottom) {
            return;
        }
        byte[] samples = sprite.samples();
        float[] decode = this.linear;
        boolean opaque = weight >= OPAQUE;
        for (int y = top; y < bottom; y++) {
            int s = Sprite.CHANNELS * ((y - sprite.y()) * sprite.width() + left - sprite.x());
            int d = ROOM * (y * this.width + left);
            for (int x = left; x < right; x++, s += Sprite.CHANNELS, d += ROOM) {
                int alpha = samples[s + 3] & ColorMath.MAX_8;
                if (opaque) {
                    float rest = this.keep[alpha];
                    room[d] = decode[samples[s] & ColorMath.MAX_8] + room[d] * rest;
                    room[d + 1] = decode[samples[s + 1] & ColorMath.MAX_8] + room[d + 1] * rest;
                    room[d + 2] = decode[samples[s + 2] & ColorMath.MAX_8] + room[d + 2] * rest;
                }
                else {
                    float rest = 1f - weight * this.unit[alpha];
                    room[d] = weight * decode[samples[s] & ColorMath.MAX_8] + room[d] * rest;
                    room[d + 1] = weight * decode[samples[s + 1] & ColorMath.MAX_8] + room[d + 1] * rest;
                    room[d + 2] = weight * decode[samples[s + 2] & ColorMath.MAX_8] + room[d + 2] * rest;
                }
            }
        }
    }

    private void overCard(float[] room, LitCard card, int x0, int y0, int x1, int y1) {
        int left = Math.max(x0, card.x());
        int right = Math.min(x1, card.x() + card.width());
        int top = Math.max(y0, card.y());
        int bottom = Math.min(y1, card.y() + card.height());
        if (left >= right || top >= bottom) {
            return;
        }
        float[] rgb = card.rgb();
        float[] alpha = card.alpha();
        for (int y = top; y < bottom; y++) {
            int p = (y - card.y()) * card.width() + left - card.x();
            int s = Patch.CHANNELS * p;
            int d = ROOM * (y * this.width + left);
            for (int x = left; x < right; x++, p++, s += Patch.CHANNELS, d += ROOM) {
                float rest = 1f - alpha[p];
                room[d] = rgb[s] + room[d] * rest;
                room[d + 1] = rgb[s + 1] + room[d + 1] * rest;
                room[d + 2] = rgb[s + 2] + room[d + 2] * rest;
            }
        }
    }

    private void addLight(float[] room, LightLayer layer, float strength, int x0, int y0, int x1, int y1) {
        int left = Math.max(x0, layer.x());
        int right = Math.min(x1, layer.x() + layer.width());
        int top = Math.max(y0, layer.y());
        int bottom = Math.min(y1, layer.y() + layer.height());
        if (left >= right || top >= bottom) {
            return;
        }
        byte[] samples = layer.samples();
        float[] decode = this.linear;
        for (int y = top; y < bottom; y++) {
            int s = LightLayer.CHANNELS * ((y - layer.y()) * layer.width() + left - layer.x());
            int d = ROOM * (y * this.width + left);
            int end = d + ROOM * (right - left);
            for (; d < end; d++, s++) {
                room[d] += strength * decode[samples[s] & ColorMath.MAX_8];
            }
        }
    }

    private void addPatch(float[] room, Patch patch, float strength, int x0, int y0, int x1, int y1) {
        int left = Math.max(x0, patch.x());
        int right = Math.min(x1, patch.x() + patch.width());
        int top = Math.max(y0, patch.y());
        int bottom = Math.min(y1, patch.y() + patch.height());
        if (left >= right || top >= bottom) {
            return;
        }
        float[] rgb = patch.rgb();
        for (int y = top; y < bottom; y++) {
            int s = Patch.CHANNELS * ((y - patch.y()) * patch.width() + left - patch.x());
            int d = ROOM * (y * this.width + left);
            int end = d + ROOM * (right - left);
            for (; d < end; d++, s++) {
                room[d] += strength * rgb[s];
            }
        }
    }

    /** A dissolve between two sprites: the layers are mixed, then laid over the room once. */
    private void lerpSprites(float[] room, Sprite from, Sprite to, float blend, int x0, int y0, int x1, int y1) {
        int left = x1;
        int right = x0;
        int top = y1;
        int bottom = y0;
        if (from != null) {
            left = Math.min(left, from.x());
            right = Math.max(right, from.x() + from.width());
            top = Math.min(top, from.y());
            bottom = Math.max(bottom, from.y() + from.height());
        }
        if (to != null) {
            left = Math.min(left, to.x());
            right = Math.max(right, to.x() + to.width());
            top = Math.min(top, to.y());
            bottom = Math.max(bottom, to.y() + to.height());
        }
        left = Math.max(left, x0);
        right = Math.min(right, x1);
        top = Math.max(top, y0);
        bottom = Math.min(bottom, y1);
        float[] decode = this.linear;
        for (int y = top; y < bottom; y++) {
            int d = ROOM * (y * this.width + left);
            for (int x = left; x < right; x++, d += ROOM) {
                float r = 0f;
                float g = 0f;
                float b = 0f;
                float a = 0f;
                if (from != null && x >= from.x() && x < from.x() + from.width()
                        && y >= from.y() && y < from.y() + from.height()) {
                    byte[] samples = from.samples();
                    int s = Sprite.CHANNELS * ((y - from.y()) * from.width() + x - from.x());
                    float share = 1f - blend;
                    r += share * decode[samples[s] & ColorMath.MAX_8];
                    g += share * decode[samples[s + 1] & ColorMath.MAX_8];
                    b += share * decode[samples[s + 2] & ColorMath.MAX_8];
                    a += share * this.unit[samples[s + 3] & ColorMath.MAX_8];
                }
                if (to != null && x >= to.x() && x < to.x() + to.width()
                        && y >= to.y() && y < to.y() + to.height()) {
                    byte[] samples = to.samples();
                    int s = Sprite.CHANNELS * ((y - to.y()) * to.width() + x - to.x());
                    r += blend * decode[samples[s] & ColorMath.MAX_8];
                    g += blend * decode[samples[s + 1] & ColorMath.MAX_8];
                    b += blend * decode[samples[s + 2] & ColorMath.MAX_8];
                    a += blend * this.unit[samples[s + 3] & ColorMath.MAX_8];
                }
                float rest = 1f - a;
                room[d] = r + room[d] * rest;
                room[d + 1] = g + room[d + 1] * rest;
                room[d + 2] = b + room[d + 2] * rest;
            }
        }
    }

    /** One frame's drawing steps, as parallel arrays that are reused from frame to frame. */
    private static final class Steps {
        private int count;
        private int[] kind = new int[INITIAL_STEPS];
        private Object[] first = new Object[INITIAL_STEPS];
        private Object[] second = new Object[INITIAL_STEPS];
        private float[] weight = new float[INITIAL_STEPS];

        void add(int stepKind, Object a, Object b, float w) {
            if (this.count == this.kind.length) {
                int size = 2 * this.count;
                this.kind = Arrays.copyOf(this.kind, size);
                this.first = Arrays.copyOf(this.first, size);
                this.second = Arrays.copyOf(this.second, size);
                this.weight = Arrays.copyOf(this.weight, size);
            }
            this.kind[this.count] = stepKind;
            this.first[this.count] = a;
            this.second[this.count] = b;
            this.weight[this.count] = w;
            this.count++;
        }

        void mark(int i, TileMask mask) {
            markObject(this.first[i], mask);
            markObject(this.second[i], mask);
        }

        private static void markObject(Object object, TileMask mask) {
            if (object instanceof Sprite) {
                Sprite sprite = (Sprite) object;
                mask.mark(sprite.x(), sprite.y(), sprite.width(), sprite.height());
            }
            else if (object instanceof LitCard) {
                LitCard card = (LitCard) object;
                mask.mark(card.x(), card.y(), card.width(), card.height());
            }
            else if (object instanceof LightLayer) {
                LightLayer layer = (LightLayer) object;
                mask.mark(layer.x(), layer.y(), layer.width(), layer.height());
            }
            else if (object instanceof Patch) {
                Patch patch = (Patch) object;
                mask.mark(patch.x(), patch.y(), patch.width(), patch.height());
            }
        }
    }
}
