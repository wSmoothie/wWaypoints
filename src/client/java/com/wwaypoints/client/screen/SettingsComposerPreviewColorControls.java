package com.wwaypoints.client.screen;

import com.wwaypoints.client.ColorUtil;
import com.wwaypoints.client.HsvPickerMath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

final class SettingsComposerPreviewColorControls {
   private SettingsComposerPreviewColorControls() {
   }

   static int addControls(SettingsScreen screen, int y, int rowH, int rowGap) {
      int pickerX = screen.composerPropsPanelX + 8;
      int pickerW = screen.composerPropsPanelW - 16;
      final int pickerGap = 6;
      final int hueW = 12;
      final int swatchSize = Math.max(14, rowH - 2);
      final int hexH = rowH;
      final int svSize = Math.min(Math.max(80, pickerW - hueW - pickerGap - 24), 128);
      final int pickerInnerW = svSize + pickerGap + hueW;
      final int svOffsetX = Math.max(0, (pickerW - pickerInnerW) / 2);
      SettingsContentRows.addRowText(screen, y, screen.detachedStylistActive() ? "Waypoint Color" : "Preview Color", null, screen.composerPropsPanelX + 8, screen.composerPropsPanelW - 16, 12);
      y += 14;
      final long animStart = screen.composerColorPreviewAnimMs;
      final boolean animExpanding = screen.composerColorPreviewAnimExpanding;
      final boolean pickerOpen = screen.composerPreviewColorPickerOpen;
      final boolean pickerVisible = pickerOpen || (!animExpanding && System.currentTimeMillis() - animStart < 180L);
      final EditBox[] previewHexBox = new EditBox[1];
      int hexBoxY = y;
      int swatchX = pickerX + svOffsetX;
      int swatchY = hexBoxY + Math.max(0, (hexH - swatchSize) / 2);
      screen.composerSetRect(screen.composerPreviewColorSwatchRect, swatchX, swatchY, swatchSize, swatchSize);
      screen.composerAddRenderableWidget(new com.wwaypoints.client.compat.CompatAbstractWidget(swatchX, swatchY, swatchSize, swatchSize, Component.empty()) {
         public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int rgb = ColorUtil.hsvToRgb(
               screen.stylistPreviewHueDeg,
               screen.stylistPreviewS,
               screen.stylistPreviewV
            ) & 0xFFFFFF;
            g.fill(this.getX(), this.getY(), this.getX() + this.getWidth(), this.getY() + this.getHeight(), 0xFF000000 | rgb);
            com.wwaypoints.client.compat.GuiCompat.renderOutline(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 0x80FFFFFF);
         }

         public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y())) {
               if (screen.composerPreviewColorPickerOpen) {
                  screen.composerClosePreviewColorPicker();
               } else {
                  screen.composerOpenPreviewColorPicker();
               }
               return true;
            }
            return false;
         }

         protected void updateWidgetNarration(NarrationElementOutput out) {
         }
      });
      EditBox hexBox = new EditBox(
         screen.composerFont(),
         swatchX + swatchSize + pickerGap,
         hexBoxY,
         Math.max(60, pickerInnerW - swatchSize - pickerGap),
         hexH,
         Component.literal("Preview Hex")
      );
      screen.composerSetRect(screen.composerPreviewColorHexRect, hexBox.getX(), hexBox.getY(), hexBox.getWidth(), hexBox.getHeight());
      hexBox.setHint(CompatEditBox.hint("#RRGGBB"));
      hexBox.setMaxLength(7);
      com.wwaypoints.client.compat.EditBoxCompat.setFilter(hexBox, HexColorText::isValidEdit);
      SettingsStylistPreviewColorController.setPreviewHexValue(screen, hexBox);
      hexBox.setResponder(v -> {
         Integer parsed = SettingsValueUtil.parseStrictRgb(v);
         if (parsed != null) {
            SettingsStylistPreviewColorController.setPreviewRgb(screen, parsed);
         }
      });
      previewHexBox[0] = hexBox;
      screen.composerAddRenderableWidget(hexBox);
      if (pickerVisible) {
         addOverlay(
            screen,
            swatchX,
            hexBoxY,
            hexH,
            svSize,
            pickerGap,
            hueW,
            pickerInnerW,
            animStart,
            animExpanding,
            previewHexBox
         );
      }
      return y + hexH + rowGap;
   }

   private static void addOverlay(
      SettingsScreen screen,
      int swatchX,
      int hexBoxY,
      int hexH,
      int svSize,
      int pickerGap,
      int hueW,
      int pickerInnerW,
      long animStart,
      boolean animExpanding,
      EditBox[] previewHexBox
   ) {
      final int overlayPad = 8;
      final int overlayW = pickerInnerW + overlayPad * 2;
      final int overlayH = svSize + overlayPad * 2;
      int overlayX = Math.min(
         Math.max(screen.composerPropsPanelX + 8, swatchX - overlayPad),
         screen.composerPropsPanelX + screen.composerPropsPanelW - overlayW - 8
      );
      int overlayY = Math.min(hexBoxY + hexH + 4, screen.composerPropsPanelY + screen.composerPropsPanelH - overlayH - 10);
      overlayY = Math.max(screen.composerPropsPanelY + 38, overlayY);
      screen.composerSetRect(screen.composerPreviewColorOverlayRect, overlayX, overlayY, overlayW, overlayH);
      screen.composerAddRenderableWidget(
         new com.wwaypoints.client.compat.CompatAbstractWidget(overlayX, overlayY, overlayW, overlayH, Component.empty()) {
            private boolean draggingSv = false;
            private boolean draggingHue = false;

            public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
               long elapsed = animExpanding ? Math.max(0L, System.currentTimeMillis() - animStart) : 200L;
               if (!animExpanding) {
                  elapsed = Math.max(0L, System.currentTimeMillis() - animStart);
               }
               float progress = !UiAnimations.enabled() ? 1.0F : Math.min(1.0F, (float)elapsed / 180.0F);
               float openEased = 1.0F - (float)Math.pow(1.0F - (double)progress, 3.0);
               float eased = animExpanding ? openEased : (1.0F - openEased);
               if (eased <= 0.01F) {
                  return;
               }
               int bx = this.getX();
               int by = this.getY() - Math.round((1.0F - eased) * 6.0F);
               int alpha = Mth.clamp(Math.round(232.0F * eased), 0, 232);
               int svX = bx + overlayPad;
               int svY = by + overlayPad;
               int hueX = svX + svSize + pickerGap;
               g.fill(bx - 2, by - 2, bx + overlayW + 2, by + overlayH + 2, Math.round(96.0F * eased) << 24);
               g.fill(bx, by, bx + overlayW, by + overlayH, alpha << 24 | 0x101416);
               com.wwaypoints.client.compat.GuiCompat.renderOutline(g, bx, by, overlayW, overlayH, Math.round(255.0F * eased) << 24 | 0x4DA3FF);
               HsvPickerRenderer.renderSaturationValueSurface(g, svX, svY, svSize, screen.stylistPreviewHueDeg, 1.0F);
               com.wwaypoints.client.compat.GuiCompat.renderOutline(g, svX, svY, svSize, svSize, 0xA0808080);
               int selX = svX + Math.round(Mth.clamp(screen.stylistPreviewS, 0.0F, 1.0F) * (svSize - 1));
               int selY = svY + Math.round(Mth.clamp(1.0F - screen.stylistPreviewV, 0.0F, 1.0F) * (svSize - 1));
               g.fill(selX - 3, selY - 3, selX + 4, selY + 4, 0xFFFFFFFF);
               g.fill(selX - 2, selY - 2, selX + 3, selY + 3, 0xFF000000);
               for (int i = 0; i < svSize; i++) {
                  float hueDeg = (float)i / Math.max(1, svSize - 1) * 360.0F;
                  int rgb = ColorUtil.hsvToRgb(hueDeg, 1.0F, 1.0F) & 0xFFFFFF;
                  g.fill(hueX, svY + i, hueX + hueW, svY + i + 1, 0xFF000000 | rgb);
               }
               com.wwaypoints.client.compat.GuiCompat.renderOutline(g, hueX, svY, hueW, svSize, 0xA0808080);
               int hueSelY = svY + Math.round(Mth.clamp(screen.stylistPreviewHueDeg / 360.0F, 0.0F, 1.0F) * (svSize - 1));
               g.fill(hueX - 2, hueSelY - 1, hueX + hueW + 2, hueSelY + 2, 0xFFFFFFFF);
               g.fill(hueX - 1, hueSelY, hueX + hueW + 1, hueSelY + 1, 0xFF000000);
            }

            private void applyMouse(double mx, double my) {
               int svX = this.getX() + overlayPad;
               int svY = this.getY() + overlayPad;
               if (this.draggingSv) {
                  HsvPickerMath.SaturationValue point = HsvPickerMath.saturationValue(mx, my, svX, svY, svSize);
                  screen.stylistPreviewS = point.saturation();
                  screen.stylistPreviewV = point.value();
               } else if (this.draggingHue) {
                  screen.stylistPreviewHueDeg = HsvPickerMath.hueDegrees(my, svY, svSize - 1);
               }
               SettingsStylistPreviewColorController.onPreviewColorChanged(screen);
               SettingsStylistPreviewColorController.setPreviewHexValue(screen, previewHexBox[0]);
            }

            public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
               if (!screen.composerPreviewColorPickerOpen) {
                  return false;
               }
               if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y())) {
                  int svX = this.getX() + overlayPad;
                  int svY = this.getY() + overlayPad;
                  int hueX = svX + svSize + pickerGap;
                  if (event.x() >= hueX && event.x() < hueX + hueW && event.y() >= svY && event.y() < svY + svSize) {
                     this.draggingHue = true;
                  } else if (event.x() >= svX && event.x() < svX + svSize && event.y() >= svY && event.y() < svY + svSize) {
                     this.draggingSv = true;
                  }
                  this.applyMouse(event.x(), event.y());
                  return true;
               }
               screen.composerClosePreviewColorPicker();
               return false;
            }

            public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
               if (event != null && event.button() == 0 && (this.draggingSv || this.draggingHue)) {
                  this.applyMouse(event.x(), event.y());
                  return true;
               }
               return false;
            }

            public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
               if (event != null && event.button() == 0) {
                  this.draggingSv = false;
                  this.draggingHue = false;
               }
               return false;
            }

            public void setFocused(boolean focused) {
               super.setFocused(false);
            }

            protected void updateWidgetNarration(NarrationElementOutput out) {
            }
         }
      );
   }
}







