package com.wwaypoints.client.screen;

import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.label.compose.ElementStyle;
import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.compose.ShapeElement;
import com.wwaypoints.client.label.compose.TextElement;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;

final class SettingsComposerSelectionControls {
   private SettingsComposerSelectionControls() {
   }

   static int addSelectedElementControls(SettingsScreen screen, int y, int rowH, int rowGap, ModConfig cfg, LabelComposition comp, Object selected) {
      ElementStyle style = screen.composerStyle(selected);
      screen.composerPropsTitle = screen.composerKindLabel(screen.composerSelectedKind);
      screen.composerPropsTitleIcon = screen.composerLayerIcon(screen.composerSelectedKind);
      screen.composerPropsTitleY = y;
      y += 42;
      if (!screen.composerIsVisible(comp, screen.composerSelectedKind)) {
         return screen.composerAddDisabledLayerNotice(y, rowH, rowGap, cfg, comp, screen.composerSelectedKind);
      }

      y = addVisibleSelectedElementControls(screen, y, rowH, rowGap, cfg, comp, selected, style);
      return SettingsComposerElementStyleControls.addVisibilityRules(screen, y, rowH, rowGap, cfg, comp, selected);
   }

   static int addVisibleSelectedElementControls(
      SettingsScreen screen,
      int y,
      int rowH,
      int rowGap,
      ModConfig cfg,
      LabelComposition comp,
      Object selected,
      ElementStyle style
   ) {
      if (!(selected instanceof ShapeElement)) {
         y = addNonShapeElementControls(screen, y, rowH, rowGap, cfg, comp, selected, style);
      }
      if (selected instanceof ShapeElement shape) {
         y = SettingsComposerShapeControls.addControls(screen, y, rowH, rowGap, cfg, comp, shape);
      }
      return y;
   }

   static int addNonShapeElementControls(
      SettingsScreen screen,
      int y,
      int rowH,
      int rowGap,
      ModConfig cfg,
      LabelComposition comp,
      Object selected,
      ElementStyle style
   ) {
      y = screen.composerAddControlRow(
         y,
         rowH,
         rowGap,
         "Scale",
         null,
         new RangedFloatSlider(0, 0, 10, rowH, () -> screen.composerElementScale(selected), v -> {
            SettingsComposerChangeCoordinator.mutatePreservingCenters(screen, cfg, comp, () -> screen.composerSetElementScale(selected, v));
            SettingsComposerChangeCoordinator.save(screen, cfg, comp);
         }, SettingsScreen.COMPOSER_ELEMENT_SCALE_MIN, SettingsScreen.COMPOSER_ELEMENT_SCALE_MAX, 0.05F, v -> Component.literal(String.format(Locale.ROOT, "%.2f", v)), SettingsComposerElementModel.scale(SettingsComposerDefaults.forScreen(screen).element(screen.composerSelectedKind)))
      );
      if (selected instanceof TextElement) {
         y = addTextElementControls(screen, y, rowH, rowGap, cfg, comp, style);
      }
      if (selected instanceof IconElement icon) {
         y = SettingsComposerIconTextControls.add(screen, y, rowH, rowGap, cfg, comp, icon, style);
      }
      y = SettingsComposerElementStyleControls.addBackgroundControls(screen, y, rowH, rowGap, cfg, comp, style);
      y = SettingsComposerElementStyleControls.addOutlineControls(screen, y, rowH, rowGap, cfg, comp, style);
      if (!(selected instanceof TextElement) && !(selected instanceof IconElement)) {
         y = SettingsComposerElementStyleControls.addNonTextElementTextControls(screen, y, rowH, rowGap, cfg, comp, selected, style);
      }
      return y;
   }

   static int addTextElementControls(SettingsScreen screen, int y, int rowH, int rowGap, ModConfig cfg, LabelComposition comp, ElementStyle style) {
      boolean detachedText = screen.detachedStylistActive();
      OffsetEditBox defaultText = new OffsetEditBox(screen.composerFont(), 0, 0, 10, rowH, Component.literal(detachedText ? "Waypoint Name" : "Default Text"), 0)
         .withUiChrome()
         .withCompactChrome();
      defaultText.withDefault(detachedText
         ? SettingsComposerDetachedControls.defaultWaypointName(screen.specialStylistActive(), screen.detachedSpecialWaypointKind())
         : SettingsDefaults.CONFIG.labelTextDefaultName);
      defaultText.setMaxLength(64);
      defaultText.setBordered(false);
      defaultText.setHint(CompatEditBox.hint(detachedText ? "Waypoint" : "wWaypoint"));
      defaultText.setValue(detachedText ? screen.detachedWaypointName() : screen.composerDefaultTextFieldValue(cfg));
      defaultText.setCursorPosition(0);
      defaultText.setHighlightPos(0);
      defaultText.setResponder(v -> {
         if (detachedText) {
            screen.setDetachedWaypointName(v);
         } else {
            screen.composerDefaultTextDraft = SettingsValueUtil.sanitizeDefaultNameInput(v);
            cfg.labelTextDefaultName = screen.composerDefaultTextDraft;
            SettingsComposerChangeCoordinator.save(screen, cfg, comp);
         }
      });
      y = screen.composerAddControlRow(y, rowH, rowGap, detachedText ? "Waypoint Name" : "Default Text", null, defaultText);
      return SettingsComposerElementStyleControls.addTextShadowControl(screen, y, rowH, rowGap, cfg, comp, style);
   }

   static int addMultiSelectionControls(SettingsScreen screen, int y, int rowH, int rowGap, ModConfig cfg, LabelComposition comp) {
      SettingsContentRows.addRowText(screen, y, screen.composerSelection.size() + " selected", null, screen.composerPropsPanelX + 8, screen.composerPropsPanelW - 16, 20);
      y += 28;
      SettingsComposerCanvasViewport.computeElementRects(screen, cfg, comp);
      float[] multiScaleCapturedScale = new float[4];
      float[] multiScaleCapturedScaleY = new float[4];
      float[] multiScaleCapturedOffX = new float[4];
      float[] multiScaleCapturedOffY = new float[4];
      float[] multiScaleCapturedWorldX = new float[4];
      float[] multiScaleCapturedWorldY = new float[4];
      double[] multiScaleCenterWorld = new double[]{0.0, 0.0};
      float[] multiScaleV = new float[]{1.0F};
      Runnable recaptureMultiScale = () -> {
         SettingsComposerCanvasViewport.computeElementRects(screen, cfg, comp);
         Map<String, Float> natY = SettingsComposerChangeCoordinator.naturalYWorld(screen, cfg, comp);
         float[] b = screen.composerSelectionBoundsF();
         float previewScale = Math.max(0.01F, SettingsComposerCanvasViewport.previewScale(screen, cfg));
         if (b != null) {
            multiScaleCenterWorld[0] = (b[0] + b[2] * 0.5F - SettingsComposerCanvasViewport.canvasViewCenterX(screen)) / previewScale;
            multiScaleCenterWorld[1] = (b[1] + b[3] * 0.5F - SettingsComposerCanvasViewport.canvasViewCenterY(screen, cfg)) / previewScale;
         }
         for (int _si = 0; _si < 4; _si++) {
            String _sk = screen.composerKindForIndex(_si);
            Object _any = screen.composerElementForKind(comp, _sk);
            multiScaleCapturedScale[_si] = _any != null ? screen.composerElementScale(_any) : 1.0F;
            multiScaleCapturedScaleY[_si] = _any != null ? screen.composerElementScaleY(_any) : 1.0F;
            multiScaleCapturedOffX[_si] = _any != null ? screen.composerOffsetX(_any) : 0.0F;
            multiScaleCapturedOffY[_si] = _any != null ? screen.composerOffsetY(_any) : 0.0F;
            Float ny = natY.get(_sk);
            multiScaleCapturedWorldX[_si] = comp.groupOffsetX + multiScaleCapturedOffX[_si];
            multiScaleCapturedWorldY[_si] = (ny != null ? ny : 0.0F) + comp.groupOffsetY + multiScaleCapturedOffY[_si];
         }
         multiScaleV[0] = 1.0F;
      };
      recaptureMultiScale.run();

      RangedFloatSlider scaleAllSlider = new RangedFloatSlider(
         0, 0, 10, rowH, () -> multiScaleV[0], v -> {
            multiScaleV[0] = v;
            float effV = v;
            for (int i = 0; i < 4; i++) {
               String kk = screen.composerKindForIndex(i);
               if (!screen.composerSelection.contains(kk)) continue;
               float cs = Math.max(1.0E-4F, multiScaleCapturedScale[i]);
               effV = Math.min(effV, SettingsScreen.COMPOSER_ELEMENT_SCALE_MAX / cs);
               effV = Math.max(effV, SettingsScreen.COMPOSER_ELEMENT_SCALE_MIN / cs);
            }
            final float fV = effV;
            screen.composerApplySelectionScaleFromSnapshot(
               cfg,
               comp,
               screen.composerSelection,
               multiScaleCapturedScale,
               multiScaleCapturedScaleY,
               multiScaleCapturedWorldX,
               multiScaleCapturedWorldY,
               multiScaleCenterWorld[0],
               multiScaleCenterWorld[1],
               fV
            );
            SettingsComposerChangeCoordinator.save(screen, cfg, comp);
         }, SettingsScreen.COMPOSER_ELEMENT_SCALE_MIN, SettingsScreen.COMPOSER_ELEMENT_SCALE_MAX, 0.05F, SettingsComposerSelectionControls::multiSelectionScaleLabel, 1.0F
      ).withLifecycle(recaptureMultiScale, () -> {
         SettingsComposerChangeCoordinator.save(screen, cfg, comp);
         recaptureMultiScale.run();
      });
      y = screen.composerAddControlRow(y, rowH, rowGap, "Scale all", null, scaleAllSlider);
      UiButton reflow = new UiButton(0, 0, 10, rowH, Component.literal("Reset transforms"), () -> {
         for (String k : screen.composerSelection) {
            Object el = screen.composerElementForKind(comp, k);
            if (el != null) {
               screen.composerSetOffsets(el, 0.0F, 0.0F);
               screen.composerSetElementScale(el, 1.0F);
            }
         }

         SettingsComposerChangeCoordinator.save(screen, cfg, comp);
      });
      return screen.composerAddControlRow(y, rowH, rowGap, "Reset", null, reflow);
   }

   static Component multiSelectionScaleLabel(float value) {
      return Component.literal(String.format(Locale.ROOT, "\u00D7%.2f", value));
   }
}







