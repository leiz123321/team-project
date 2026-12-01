/**
 * The table's software compositor. Swing cannot run the three-dimensional
 * scene the table was designed in, so this package rebuilds the same picture
 * on the processor, in linear light, from layers that were rendered ahead of
 * time: the empty table, a card lying in each slot, every stack of chips, and
 * the dealer button. A {@link view.stage.Stage} holds what lies on the felt
 * and the timeline of cues that change it; a {@link view.stage.StagePanel}
 * is the Swing component that shows it and lets a screen paint over it.
 *
 * <p>The layers are the asset pack under {@code /stage} on the classpath.
 *
 * <p>This package depends on nothing but the JDK. Nothing but the view layer
 * may use it: the screens in {@code view} and their tools. It is kept as it
 * comes from the project that renders the table; changes are made there, not
 * here.
 */
package view.stage;
