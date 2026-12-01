/**
 * The drawing kit that every screen shares: the palette and the typography in
 * one place, a painter that works in design units and scales them to the
 * window, and the hand-painted controls. Nothing here uses a stock Swing
 * widget.
 *
 * <p>Screens are designed on a frame of 1920 by 1080 design units. A
 * {@link view.ui.Viewport} fits that frame into a component of any size, a
 * {@link view.ui.Canvas} draws on it in design units, and a
 * {@link view.ui.Screen} hosts {@link view.ui.Control}s and passes them the
 * pointer.
 *
 * <p>Classes here may use {@code interface_adapter}, the JDK, and Swing. They
 * must not refer to interactors, entities, or data access classes.
 */
package view.ui;
