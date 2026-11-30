package io.arconia.dev.ui.api;

import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A page of the Dev UI that shows a set of cards.
 */
@Incubating
public final class CardsPage implements DevUiPage {

    private static final String DEFAULT_ICON = "layout-grid";

    private final String id;

    private final String title;

    private final String icon;

    private final int order;

    @Nullable
    private final DevUiSection section;

    private final CardWidth cardWidth;

    private final Supplier<List<Card>> cards;

    private CardsPage(Builder builder) {
        this.id = Names.validate(builder.id, "id");
        Assert.hasText(builder.title, "title cannot be null or empty");
        Assert.notNull(builder.cardWidth, "cardWidth cannot be null");
        Assert.notNull(builder.cards, "cards cannot be null");
        this.title = builder.title;
        this.icon = Names.validate(builder.icon, "icon");
        this.order = builder.order;
        this.section = builder.section;
        this.cardWidth = builder.cardWidth;
        this.cards = builder.cards;
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String getTitle() {
        return title;
    }

    @Override
    public String getIcon() {
        return icon;
    }

    @Override
    public int getOrder() {
        return order;
    }

    @Override
    @Nullable
    public DevUiSection getSection() {
        return section;
    }

    /**
     * The minimum width of each card. Cards are laid out in as many columns as fit on the page.
     */
    public CardWidth getCardWidth() {
        return cardWidth;
    }

    /**
     * Supplies the cards of the page, called whenever the Dev UI needs them.
     */
    public Supplier<List<Card>> getCards() {
        return cards;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for {@link CardsPage}.
     */
    public static final class Builder {

        @Nullable
        private String id;
        @Nullable
        private String title;
        private String icon = DEFAULT_ICON;
        private int order;
        @Nullable
        private DevUiSection section;
        private CardWidth cardWidth = CardWidth.REGULAR;
        @Nullable
        private Supplier<List<Card>> cards;

        private Builder() {}

        /**
         * The identifier of the page, unique among the pages of the Dev UI and used in its URL.
         * It can only contain lowercase letters, digits, and single hyphens between them. A
         * page listed in the navigation cannot use {@code overview} or {@code modules}, which
         * are reserved for the start page of the Dev UI and for its Modules page. Such a page
         * is left out and reported in the application log. A page of a module can use them.
         */
        public Builder id(String id) {
            this.id = id;
            return this;
        }

        /**
         * The title of the page, shown in the navigation.
         */
        public Builder title(String title) {
            this.title = title;
            return this;
        }

        /**
         * The icon of the page, shown next to its title in the navigation.
         * It is the name of an icon of the <a href="https://lucide.dev/icons">Lucide</a>
         * icon set, such as {@code database}.
         */
        public Builder icon(String icon) {
            this.icon = icon;
            return this;
        }

        /**
         * The position of the page in the navigation, or among the pages
         * of its section when it has one. Pages with a lower value come first,
         * and pages with the same value are sorted by title.
         */
        public Builder order(int order) {
            this.order = order;
            return this;
        }

        /**
         * The section of the navigation the page is listed in, if any.
         * A page without a section is listed on its own.
         */
        public Builder section(@Nullable DevUiSection section) {
            this.section = section;
            return this;
        }

        /**
         * The minimum width of each card, {@link CardWidth#REGULAR} by default. Cards are laid
         * out in as many columns as fit on the page, so wider cards mean fewer columns. Use
         * {@link CardWidth#WIDE} for cards with a lot of content.
         */
        public Builder cardWidth(CardWidth cardWidth) {
            this.cardWidth = cardWidth;
            return this;
        }

        /**
         * Supplies the cards of the page. The supplier is called whenever the Dev UI needs the
         * cards, never when the application starts, so it can read the state of the
         * application. It can be called several times while someone looks at the page, for
         * example when they reload it or open one of its logs, so it should be quick and have
         * no side effects. Opening a log calls the supplier again to find the log, so a log
         * must not depend on cards supplied earlier.
         * <p>
         * The supplier runs on the thread of the request that needs the cards, and two requests
         * can call it at the same time, so it must be thread-safe. When it fails or returns
         * {@code null}, the failure is logged and shown in place of the page, and the
         * application is not affected.
         */
        public Builder cards(Supplier<List<Card>> cards) {
            this.cards = cards;
            return this;
        }

        public CardsPage build() {
            return new CardsPage(this);
        }

    }

}
