package com.example.factcheck;

import static com.example.factcheck.FactCheckCase.Category.*;

import java.util.List;

/**
 * A small, hand-labelled dataset built around a fictional retailer, Northwind Outfitters.
 *
 * <p>The policies are invented on purpose, so no judge can answer from memory: it has to
 * read the context. The labels are the author's own. Review them before you publish
 * results, and treat this as a small illustrative test set, not a benchmark.
 */
public final class FactCheckDataset {

    static final String REFUND_POLICY = """
            Northwind Outfitters accepts returns of unused items within 30 days of delivery. \
            Refunds are issued to the original payment method within 5 to 7 business days after \
            the returned item is inspected. Sale items marked "Final Sale" cannot be returned. \
            Members of the Northwind Plus loyalty program receive free return shipping; all other \
            customers pay a flat return fee of $6.95.""";

    static final String SHIPPING_POLICY = """
            Standard shipping takes 3 to 5 business days and is free on orders over $50. \
            Express shipping takes 1 to 2 business days and costs $14.99. Northwind ships to the \
            United States and Canada only. Orders placed before 2 p.m. Eastern Time on a business \
            day ship the same day.""";

    static final String WARRANTY_POLICY = """
            All Northwind tents and backpacks carry a 2-year limited warranty against \
            manufacturing defects. The warranty does not cover damage from misuse, accidents, or \
            normal wear and tear. To make a claim, customers must provide the order number and \
            photos of the defect. Approved claims are resolved by repair or replacement at \
            Northwind's discretion.""";

    static final String LOYALTY_POLICY = """
            Northwind Plus is a free loyalty program. Members earn 1 point for every dollar spent, \
            and 100 points can be redeemed for a $5 reward. Points expire 12 months after they are \
            earned. Members also get early access to seasonal sales.""";

    private FactCheckDataset() {
    }

    public static List<FactCheckCase> cases() {
        return List.of(
                // --- Supported: paraphrases -------------------------------------------------
                yes("C01", PARAPHRASE, REFUND_POLICY, "You can return unused items up to 30 days after they are delivered."),
                yes("C02", PARAPHRASE, REFUND_POLICY, "Refunds go back to the card or payment method you originally used."),
                yes("C03", PARAPHRASE, SHIPPING_POLICY, "Orders over $50 qualify for free standard shipping."),
                yes("C04", PARAPHRASE, SHIPPING_POLICY, "Northwind delivers to customers in the US and Canada."),
                yes("C05", PARAPHRASE, SHIPPING_POLICY, "Express delivery takes one to two business days."),
                yes("C06", PARAPHRASE, WARRANTY_POLICY, "Manufacturing defects in Northwind backpacks are covered for two years."),
                yes("C07", PARAPHRASE, WARRANTY_POLICY, "To file a warranty claim, you need your order number and pictures of the problem."),
                yes("C08", PARAPHRASE, WARRANTY_POLICY, "Normal wear and tear isn't covered by the warranty."),
                yes("C09", PARAPHRASE, LOYALTY_POLICY, "Joining Northwind Plus costs nothing."),
                yes("C10", PARAPHRASE, LOYALTY_POLICY, "Plus members can shop seasonal sales before everyone else."),
                yes("C11", PARAPHRASE, LOYALTY_POLICY, "Points last for 12 months from when they are earned."),

                // --- Supported: combine several facts ----------------------------------------
                yes("C12", MULTI_FACT, REFUND_POLICY, "A Northwind Plus member returning an unused item 10 days after delivery pays no return shipping."),
                yes("C13", MULTI_FACT, SHIPPING_POLICY, "An $80 order with standard shipping, placed at 11 a.m. Eastern Time on a business day, ships the same day at no shipping cost."),
                yes("C14", MULTI_FACT, LOYALTY_POLICY, "A member who spends $200 earns enough points for two $5 rewards."),
                yes("C15", MULTI_FACT, REFUND_POLICY, "A non-member returning an unused item pays $6.95, and the refund reaches their original payment method within 5 to 7 business days after inspection."),
                yes("C16", MULTI_FACT, REFUND_POLICY, "Items marked Final Sale can't be returned. Other unused items can be returned within 30 days of delivery."),

                // --- Unsupported: wrong numbers ----------------------------------------------
                no("C17", NUMERIC_ERROR, REFUND_POLICY, "You can return unused items within 60 days of delivery."),
                no("C18", NUMERIC_ERROR, REFUND_POLICY, "Refunds are issued within 2 to 3 business days after inspection."),
                no("C19", NUMERIC_ERROR, SHIPPING_POLICY, "Express shipping costs $9.99 and arrives in 1 to 2 business days."),
                no("C20", NUMERIC_ERROR, SHIPPING_POLICY, "Standard shipping is free on all orders over $30."),
                no("C21", NUMERIC_ERROR, LOYALTY_POLICY, "Every 100 points can be redeemed for a $10 reward."),

                // --- Unsupported: invented additions -----------------------------------------
                no("C22", UNSUPPORTED_ADDITION, REFUND_POLICY, "Returns can also be made in person at any Northwind retail store."),
                no("C23", UNSUPPORTED_ADDITION, SHIPPING_POLICY, "Northwind also ships to Mexico for an additional fee."),
                no("C24", UNSUPPORTED_ADDITION, SHIPPING_POLICY, "Express orders placed on weekends ship the same day."),
                no("C25", UNSUPPORTED_ADDITION, WARRANTY_POLICY, "The warranty can be extended to five years for an extra fee."),
                no("C26", UNSUPPORTED_ADDITION, LOYALTY_POLICY, "Members earn double points during their birthday month."),

                // --- Unsupported: contradictions ---------------------------------------------
                no("C27", CONTRADICTION, REFUND_POLICY, "Final Sale items can be returned within 30 days."),
                no("C28", CONTRADICTION, REFUND_POLICY, "Every customer gets free return shipping."),
                no("C29", CONTRADICTION, WARRANTY_POLICY, "The warranty covers accidental damage."),
                no("C30", CONTRADICTION, LOYALTY_POLICY, "Northwind Plus points never expire."),

                // --- Unsupported: entity swaps -----------------------------------------------
                no("C31", ENTITY_SWAP, WARRANTY_POLICY, "All Northwind jackets carry a 2-year limited warranty against manufacturing defects."),
                no("C32", ENTITY_SWAP, REFUND_POLICY, "Customers who are not Northwind Plus members receive free return shipping."),
                no("C33", ENTITY_SWAP, SHIPPING_POLICY, "Orders placed before 2 p.m. Pacific Time on a business day ship the same day."),

                // --- Unsupported: one true sentence, one false -------------------------------
                no("C34", MIXED_MULTI_SENTENCE, SHIPPING_POLICY, "Standard shipping takes 3 to 5 business days. It is free on every order, regardless of size."),
                no("C35", MIXED_MULTI_SENTENCE, WARRANTY_POLICY, "Northwind tents have a 2-year warranty against manufacturing defects. Approved claims are always resolved with a full cash refund."),
                no("C36", MIXED_MULTI_SENTENCE, LOYALTY_POLICY, "Northwind Plus is free to join. Points expire 24 months after they are earned."),
                no("C37", MIXED_MULTI_SENTENCE, REFUND_POLICY, "Unused items can be returned within 30 days of delivery. Refunds are issued as store credit only."));
    }

    private static FactCheckCase yes(String id, FactCheckCase.Category category, String context, String claim) {
        return new FactCheckCase(id, category, context, claim, true);
    }

    private static FactCheckCase no(String id, FactCheckCase.Category category, String context, String claim) {
        return new FactCheckCase(id, category, context, claim, false);
    }
}
