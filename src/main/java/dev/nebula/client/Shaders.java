package dev.nebula.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/** Animowane tło menu liczone na karcie graficznej. */
final class Shaders {
    private static final ShaderProgramKey AURORA = new ShaderProgramKey(
            Identifier.of("nebulaclient", "core/aurora"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);

    static void aurora(DrawContext c, int width, int height, float alpha) {
        c.draw(); // to, co czeka w buforze, musi trafić pod spód
        ShaderProgram program = RenderSystem.setShader(AURORA);
        if (program == null) return; // shader się nie wczytał: zostaje zwykłe tło
        if (program.getUniform("Time") != null) {
            program.getUniform("Time").set((System.currentTimeMillis() % 3_600_000L) / 1000f);
        }
        if (program.getUniform("Style") != null) program.getUniform("Style").set((float) Draw.theme);
        if (program.getUniform("PrevStyle") != null) program.getUniform("PrevStyle").set((float) Draw.previousTheme);
        if (program.getUniform("Blend") != null) program.getUniform("Blend").set(Draw.progress());
        int color = Math.round(255 * Math.max(0, Math.min(1, alpha))) << 24 | Draw.accent() & 0xFFFFFF;
        Matrix4f m = c.getMatrices().peek().getPositionMatrix();
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_TEXTURE_COLOR);
        b.vertex(m, 0, 0, 0).texture(0, 0).color(color);
        b.vertex(m, 0, height, 0).texture(0, 1).color(color);
        b.vertex(m, width, height, 0).texture(1, 1).color(color);
        b.vertex(m, width, 0, 0).texture(1, 0).color(color);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        BufferRenderer.drawWithGlobalProgram(b.end());
    }
}
