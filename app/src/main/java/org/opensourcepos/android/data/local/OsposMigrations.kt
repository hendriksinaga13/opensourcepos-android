package org.opensourcepos.android.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object OsposMigrations {

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Extend existing Phase 1 tables safely
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN tax_category_id INTEGER")
            db.execSQL("ALTER TABLE ospos_customers ADD COLUMN points REAL NOT NULL DEFAULT 0.0")
            db.execSQL("ALTER TABLE ospos_customers ADD COLUMN tax_code_id INTEGER")
            db.execSQL("ALTER TABLE ospos_customers ADD COLUMN package_id INTEGER")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN dinner_table_id INTEGER")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN reward_points_earned REAL NOT NULL DEFAULT 0.0")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN reward_points_redeemed REAL NOT NULL DEFAULT 0.0")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN sync_status INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN remote_id TEXT")

            // 2. Item Kits
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_item_kits` (
                    `item_kit_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `item_kit_number` TEXT,
                    `name` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `price_option` INTEGER NOT NULL,
                    `kit_discount` REAL NOT NULL,
                    `kit_discount_type` INTEGER NOT NULL,
                    `unit_price` REAL NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_kits_item_kit_number` ON `ospos_item_kits` (`item_kit_number`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_item_kit_items` (
                    `item_kit_id` INTEGER NOT NULL,
                    `item_id` INTEGER NOT NULL,
                    `quantity` REAL NOT NULL,
                    `kit_sequence` INTEGER NOT NULL,
                    PRIMARY KEY(`item_kit_id`, `item_id`),
                    FOREIGN KEY(`item_kit_id`) REFERENCES `ospos_item_kits`(`item_kit_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`item_id`) REFERENCES `ospos_items`(`item_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_kit_items_item_kit_id` ON `ospos_item_kit_items` (`item_kit_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_kit_items_item_id` ON `ospos_item_kit_items` (`item_id`)")

            // 3. Dynamic Attributes
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_attribute_definitions` (
                    `definition_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `definition_name` TEXT NOT NULL,
                    `definition_type` TEXT NOT NULL,
                    `definition_unit` TEXT NOT NULL,
                    `definition_flags` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_attribute_values` (
                    `attribute_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `definition_id` INTEGER NOT NULL,
                    `attribute_value` TEXT NOT NULL,
                    FOREIGN KEY(`definition_id`) REFERENCES `ospos_attribute_definitions`(`definition_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_attribute_values_definition_id` ON `ospos_attribute_values` (`definition_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_attribute_links` (
                    `link_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `attribute_id` INTEGER NOT NULL,
                    `definition_id` INTEGER NOT NULL,
                    `item_id` INTEGER,
                    `sale_id` INTEGER,
                    `receiving_id` INTEGER,
                    FOREIGN KEY(`definition_id`) REFERENCES `ospos_attribute_definitions`(`definition_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`attribute_id`) REFERENCES `ospos_attribute_values`(`attribute_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_attribute_links_definition_id` ON `ospos_attribute_links` (`definition_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_attribute_links_attribute_id` ON `ospos_attribute_links` (`attribute_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_attribute_links_item_id` ON `ospos_attribute_links` (`item_id`)")

            // 4. Multi-Tier Tax / VAT / GST
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_tax_categories` (
                    `tax_category_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `tax_category` TEXT NOT NULL,
                    `tax_group_sequence` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_tax_jurisdictions` (
                    `jurisdiction_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `jurisdiction_name` TEXT NOT NULL,
                    `tax_group` TEXT NOT NULL,
                    `tax_type` INTEGER NOT NULL,
                    `reporting_authority` TEXT NOT NULL,
                    `tax_group_sequence` INTEGER NOT NULL,
                    `cascade_sequence` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_tax_codes` (
                    `tax_code_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `tax_code` TEXT NOT NULL,
                    `tax_code_name` TEXT NOT NULL,
                    `city` TEXT NOT NULL,
                    `state` TEXT NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ospos_tax_codes_tax_code` ON `ospos_tax_codes` (`tax_code`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_tax_rates` (
                    `tax_rate_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `rate_tax_code_id` INTEGER NOT NULL,
                    `rate_tax_category_id` INTEGER NOT NULL,
                    `rate_jurisdiction_id` INTEGER NOT NULL,
                    `tax_rate` REAL NOT NULL,
                    `tax_rounding_code` INTEGER NOT NULL,
                    FOREIGN KEY(`rate_tax_code_id`) REFERENCES `ospos_tax_codes`(`tax_code_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`rate_tax_category_id`) REFERENCES `ospos_tax_categories`(`tax_category_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`rate_jurisdiction_id`) REFERENCES `ospos_tax_jurisdictions`(`jurisdiction_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_tax_rates_rate_tax_code_id` ON `ospos_tax_rates` (`rate_tax_code_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_tax_rates_rate_tax_category_id` ON `ospos_tax_rates` (`rate_tax_category_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_tax_rates_rate_jurisdiction_id` ON `ospos_tax_rates` (`rate_jurisdiction_id`)")

            // 5. Giftcards
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_giftcards` (
                    `giftcard_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `record_time` INTEGER NOT NULL,
                    `giftcard_number` TEXT NOT NULL,
                    `value` REAL NOT NULL,
                    `deleted` INTEGER NOT NULL,
                    `person_id` INTEGER
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ospos_giftcards_giftcard_number` ON `ospos_giftcards` (`giftcard_number`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_giftcard_transactions` (
                    `trans_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `giftcard_id` INTEGER NOT NULL,
                    `sale_id` INTEGER,
                    `amount_delta` REAL NOT NULL,
                    `balance_after` REAL NOT NULL,
                    `trans_time` INTEGER NOT NULL,
                    `note` TEXT NOT NULL,
                    FOREIGN KEY(`giftcard_id`) REFERENCES `ospos_giftcards`(`giftcard_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_giftcard_transactions_giftcard_id` ON `ospos_giftcard_transactions` (`giftcard_id`)")

            // 6. Customer Rewards
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_customers_packages` (
                    `package_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `package_name` TEXT NOT NULL,
                    `points_percent` REAL NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_customers_points` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `person_id` INTEGER NOT NULL,
                    `package_id` INTEGER,
                    `sale_id` INTEGER,
                    `points_earned` REAL NOT NULL,
                    `record_time` INTEGER NOT NULL,
                    `note` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_customers_points_person_id` ON `ospos_customers_points` (`person_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_customers_points_sale_id` ON `ospos_customers_points` (`sale_id`)")

            // 7. Dinner Tables
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_dinner_tables` (
                    `dinner_table_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `status` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )

            // 8. Sync Outbox Queue
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_sync_queue` (
                    `queue_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `entity_type` TEXT NOT NULL,
                    `entity_id` INTEGER NOT NULL,
                    `operation` TEXT NOT NULL,
                    `payload_json` TEXT NOT NULL,
                    `status` INTEGER NOT NULL,
                    `retry_count` INTEGER NOT NULL,
                    `last_error` TEXT,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_sync_queue_status` ON `ospos_sync_queue` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_sync_queue_entity_type_entity_id` ON `ospos_sync_queue` (`entity_type`, `entity_id`)")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Stock Transfers
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_stock_transfers` (
                    `transfer_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `from_location_id` INTEGER NOT NULL,
                    `to_location_id` INTEGER NOT NULL,
                    `employee_id` INTEGER NOT NULL,
                    `received_by_employee_id` INTEGER,
                    `status` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `completed_at` INTEGER,
                    `note` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_transfers_from_location_id` ON `ospos_stock_transfers` (`from_location_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_transfers_to_location_id` ON `ospos_stock_transfers` (`to_location_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_transfers_status` ON `ospos_stock_transfers` (`status`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_stock_transfer_items` (
                    `transfer_id` INTEGER NOT NULL,
                    `item_id` INTEGER NOT NULL,
                    `item_name` TEXT NOT NULL,
                    `quantity` REAL NOT NULL,
                    PRIMARY KEY(`transfer_id`, `item_id`),
                    FOREIGN KEY(`transfer_id`) REFERENCES `ospos_stock_transfers`(`transfer_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_transfer_items_transfer_id` ON `ospos_stock_transfer_items` (`transfer_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_transfer_items_item_id` ON `ospos_stock_transfer_items` (`item_id`)")

            // 2. Stock Opnames
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_stock_opnames` (
                    `opname_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `location_id` INTEGER NOT NULL,
                    `employee_id` INTEGER NOT NULL,
                    `status` INTEGER NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `finalized_at` INTEGER,
                    `note` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_opnames_location_id` ON `ospos_stock_opnames` (`location_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_opnames_status` ON `ospos_stock_opnames` (`status`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_stock_opname_items` (
                    `opname_id` INTEGER NOT NULL,
                    `item_id` INTEGER NOT NULL,
                    `item_name` TEXT NOT NULL,
                    `system_quantity` REAL NOT NULL,
                    `counted_quantity` REAL NOT NULL,
                    `variance` REAL NOT NULL,
                    PRIMARY KEY(`opname_id`, `item_id`),
                    FOREIGN KEY(`opname_id`) REFERENCES `ospos_stock_opnames`(`opname_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_opname_items_opname_id` ON `ospos_stock_opname_items` (`opname_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_stock_opname_items_item_id` ON `ospos_stock_opname_items` (`item_id`)")

            // 3. Accounts Receivable
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_receivables` (
                    `receivable_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `sale_id` INTEGER NOT NULL,
                    `customer_id` INTEGER,
                    `invoice_number` TEXT NOT NULL,
                    `total_amount` REAL NOT NULL,
                    `paid_amount` REAL NOT NULL,
                    `remaining_amount` REAL NOT NULL,
                    `status` INTEGER NOT NULL,
                    `due_date` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ospos_receivables_sale_id` ON `ospos_receivables` (`sale_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_receivables_customer_id` ON `ospos_receivables` (`customer_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_receivables_status` ON `ospos_receivables` (`status`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_receivable_payments` (
                    `payment_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `receivable_id` INTEGER NOT NULL,
                    `amount` REAL NOT NULL,
                    `payment_type` TEXT NOT NULL,
                    `employee_id` INTEGER NOT NULL,
                    `payment_time` INTEGER NOT NULL,
                    `note` TEXT NOT NULL,
                    FOREIGN KEY(`receivable_id`) REFERENCES `ospos_receivables`(`receivable_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_receivable_payments_receivable_id` ON `ospos_receivable_payments` (`receivable_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_receivable_payments_payment_time` ON `ospos_receivable_payments` (`payment_time`)")

            // 4. Kitchen Order Tickets (KOT)
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_kot_tickets` (
                    `kot_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `sale_id` INTEGER,
                    `dinner_table_name` TEXT,
                    `cashier_name` TEXT NOT NULL,
                    `printed_at` INTEGER NOT NULL,
                    `note` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_kot_tickets_sale_id` ON `ospos_kot_tickets` (`sale_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_kot_items` (
                    `kot_item_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `kot_id` INTEGER NOT NULL,
                    `item_id` INTEGER NOT NULL,
                    `item_name` TEXT NOT NULL,
                    `quantity_printed` REAL NOT NULL,
                    FOREIGN KEY(`kot_id`) REFERENCES `ospos_kot_tickets`(`kot_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_kot_items_kot_id` ON `ospos_kot_items` (`kot_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_kot_items_item_id` ON `ospos_kot_items` (`item_id`)")
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Extend existing tables for Culinary / F&B
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN kitchen_station TEXT NOT NULL DEFAULT 'KITCHEN'")
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN item_kind INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN unit_of_measure TEXT NOT NULL DEFAULT 'pcs'")

            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN order_type TEXT NOT NULL DEFAULT 'DINE_IN'")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN delivery_channel TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE ospos_sales ADD COLUMN service_charge REAL NOT NULL DEFAULT 0.0")

            db.execSQL("ALTER TABLE ospos_sales_items ADD COLUMN modifiers_summary TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ospos_sales_items ADD COLUMN item_note TEXT NOT NULL DEFAULT ''")

            db.execSQL("ALTER TABLE ospos_kot_tickets ADD COLUMN station TEXT NOT NULL DEFAULT 'KITCHEN'")
            db.execSQL("ALTER TABLE ospos_kot_tickets ADD COLUMN kds_status INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ospos_kot_tickets ADD COLUMN order_type TEXT NOT NULL DEFAULT 'DINE_IN'")
            db.execSQL("ALTER TABLE ospos_kot_tickets ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0")

            db.execSQL("ALTER TABLE ospos_kot_items ADD COLUMN modifiers_summary TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ospos_kot_items ADD COLUMN item_note TEXT NOT NULL DEFAULT ''")

            // 2. Modifier Groups & Options
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_modifier_groups` (
                    `group_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `selection_type` TEXT NOT NULL,
                    `required` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_modifier_options` (
                    `option_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `group_id` INTEGER NOT NULL,
                    `name` TEXT NOT NULL,
                    `price_delta` REAL NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL,
                    FOREIGN KEY(`group_id`) REFERENCES `ospos_modifier_groups`(`group_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_modifier_options_group_id` ON `ospos_modifier_options` (`group_id`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_item_modifier_groups` (
                    `item_id` INTEGER NOT NULL,
                    `group_id` INTEGER NOT NULL,
                    PRIMARY KEY(`item_id`, `group_id`),
                    FOREIGN KEY(`item_id`) REFERENCES `ospos_items`(`item_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`group_id`) REFERENCES `ospos_modifier_groups`(`group_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_modifier_groups_item_id` ON `ospos_item_modifier_groups` (`item_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_modifier_groups_group_id` ON `ospos_item_modifier_groups` (`group_id`)")

            // 3. Item Recipes (BOM)
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_item_recipes` (
                    `menu_item_id` INTEGER NOT NULL,
                    `ingredient_item_id` INTEGER NOT NULL,
                    `quantity_required` REAL NOT NULL,
                    `unit_note` TEXT NOT NULL,
                    PRIMARY KEY(`menu_item_id`, `ingredient_item_id`),
                    FOREIGN KEY(`menu_item_id`) REFERENCES `ospos_items`(`item_id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`ingredient_item_id`) REFERENCES `ospos_items`(`item_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_recipes_menu_item_id` ON `ospos_item_recipes` (`menu_item_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_item_recipes_ingredient_item_id` ON `ospos_item_recipes` (`ingredient_item_id`)")

            // 4. Delivery Channels (Ojol)
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_delivery_channels` (
                    `channel_code` TEXT PRIMARY KEY NOT NULL,
                    `display_name` TEXT NOT NULL,
                    `markup_percent` REAL NOT NULL,
                    `commission_percent` REAL NOT NULL,
                    `enabled` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Extend ospos_delivery_channels with Ojol Bridge API config & auto-accept settings
            db.execSQL("ALTER TABLE ospos_delivery_channels ADD COLUMN api_base_url TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ospos_delivery_channels ADD COLUMN api_token TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ospos_delivery_channels ADD COLUMN outlet_id TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ospos_delivery_channels ADD COLUMN auto_accept INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ospos_delivery_channels ADD COLUMN auto_print_kot INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE ospos_delivery_channels ADD COLUMN polling_interval_sec INTEGER NOT NULL DEFAULT 15")

            // 2. Incoming Ojol Orders
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_ojol_orders` (
                    `ojol_order_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `external_order_id` TEXT NOT NULL,
                    `channel_code` TEXT NOT NULL,
                    `short_order_code` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `customer_name` TEXT NOT NULL,
                    `driver_name` TEXT NOT NULL,
                    `driver_phone` TEXT NOT NULL,
                    `pickup_pin` TEXT NOT NULL,
                    `order_note` TEXT NOT NULL,
                    `subtotal` REAL NOT NULL,
                    `commission_amount` REAL NOT NULL,
                    `net_payout` REAL NOT NULL,
                    `linked_sale_id` INTEGER,
                    `reject_reason` TEXT NOT NULL,
                    `is_simulated` INTEGER NOT NULL,
                    `raw_payload_json` TEXT NOT NULL,
                    `received_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ospos_ojol_orders_external_order_id` ON `ospos_ojol_orders` (`external_order_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_ojol_orders_channel_code` ON `ospos_ojol_orders` (`channel_code`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_ojol_orders_status` ON `ospos_ojol_orders` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_ojol_orders_received_at` ON `ospos_ojol_orders` (`received_at`)")

            // 3. Incoming Ojol Order Items
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_ojol_order_items` (
                    `ojol_item_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `ojol_order_id` INTEGER NOT NULL,
                    `external_sku` TEXT NOT NULL,
                    `matched_item_id` INTEGER,
                    `item_name` TEXT NOT NULL,
                    `quantity` REAL NOT NULL,
                    `unit_price` REAL NOT NULL,
                    `modifiers_summary` TEXT NOT NULL,
                    `item_note` TEXT NOT NULL,
                    `kitchen_station` TEXT NOT NULL,
                    FOREIGN KEY(`ojol_order_id`) REFERENCES `ospos_ojol_orders`(`ojol_order_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_ojol_order_items_ojol_order_id` ON `ospos_ojol_order_items` (`ojol_order_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_ojol_order_items_matched_item_id` ON `ospos_ojol_order_items` (`matched_item_id`)")
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE ospos_dinner_tables ADD COLUMN area_name TEXT NOT NULL DEFAULT 'Indoor'")
            db.execSQL("ALTER TABLE ospos_dinner_tables ADD COLUMN shape TEXT NOT NULL DEFAULT 'SQUARE'")
            db.execSQL("ALTER TABLE ospos_dinner_tables ADD COLUMN seats INTEGER NOT NULL DEFAULT 4")
            db.execSQL("ALTER TABLE ospos_dinner_tables ADD COLUMN pos_x REAL NOT NULL DEFAULT 0.05")
            db.execSQL("ALTER TABLE ospos_dinner_tables ADD COLUMN pos_y REAL NOT NULL DEFAULT 0.05")
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN is_favorite INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // 1. Product photos column on ospos_items
            db.execSQL("ALTER TABLE ospos_items ADD COLUMN image_path TEXT NOT NULL DEFAULT ''")

            // 2. QR Self-Order tables
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_self_orders` (
                    `self_order_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `table_id` INTEGER NOT NULL,
                    `table_name` TEXT NOT NULL,
                    `customer_name` TEXT NOT NULL,
                    `order_note` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `subtotal` REAL NOT NULL,
                    `linked_sale_id` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_self_orders_table_id` ON `ospos_self_orders` (`table_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_self_orders_status` ON `ospos_self_orders` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_self_orders_created_at` ON `ospos_self_orders` (`created_at`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_self_order_items` (
                    `self_order_item_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `self_order_id` INTEGER NOT NULL,
                    `item_id` INTEGER NOT NULL,
                    `item_name` TEXT NOT NULL,
                    `quantity` REAL NOT NULL,
                    `unit_price` REAL NOT NULL,
                    `item_note` TEXT NOT NULL,
                    `kitchen_station` TEXT NOT NULL,
                    FOREIGN KEY(`self_order_id`) REFERENCES `ospos_self_orders`(`self_order_id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_self_order_items_self_order_id` ON `ospos_self_order_items` (`self_order_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_self_order_items_item_id` ON `ospos_self_order_items` (`item_id`)")

            // 3. Waiting List
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_waiting_list` (
                    `waitlist_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `queue_code` TEXT NOT NULL,
                    `guest_name` TEXT NOT NULL,
                    `phone_number` TEXT NOT NULL,
                    `party_size` INTEGER NOT NULL,
                    `preferred_area` TEXT NOT NULL,
                    `note` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `assigned_table_id` INTEGER,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_waiting_list_status` ON `ospos_waiting_list` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_waiting_list_created_at` ON `ospos_waiting_list` (`created_at`)")

            // 4. Table Reservations
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_table_reservations` (
                    `reservation_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `table_id` INTEGER NOT NULL,
                    `table_name` TEXT NOT NULL,
                    `guest_name` TEXT NOT NULL,
                    `phone_number` TEXT NOT NULL,
                    `party_size` INTEGER NOT NULL,
                    `reservation_time` INTEGER NOT NULL,
                    `duration_minutes` INTEGER NOT NULL,
                    `deposit_amount` REAL NOT NULL,
                    `deposit_payment_type` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `note` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `updated_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_table_reservations_table_id` ON `ospos_table_reservations` (`table_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_table_reservations_reservation_time` ON `ospos_table_reservations` (`reservation_time`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_table_reservations_status` ON `ospos_table_reservations` (`status`)")

            // 5. Promo Rules
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_promo_rules` (
                    `promo_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `promo_type` TEXT NOT NULL,
                    `voucher_code` TEXT NOT NULL,
                    `discount_percent` REAL NOT NULL,
                    `discount_amount` REAL NOT NULL,
                    `min_spend` REAL NOT NULL,
                    `start_hour` INTEGER NOT NULL,
                    `end_hour` INTEGER NOT NULL,
                    `buy_qty` INTEGER NOT NULL,
                    `free_qty` INTEGER NOT NULL,
                    `target_category` TEXT NOT NULL,
                    `active` INTEGER NOT NULL,
                    `deleted` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_promo_rules_voucher_code` ON `ospos_promo_rules` (`voucher_code`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_promo_rules_active` ON `ospos_promo_rules` (`active`)")

            // 6. Staff Shifts & Tips
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_staff_shifts` (
                    `shift_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `employee_id` INTEGER NOT NULL,
                    `employee_name` TEXT NOT NULL,
                    `clock_in` INTEGER NOT NULL,
                    `clock_out` INTEGER,
                    `duration_minutes` INTEGER NOT NULL,
                    `tips_share` REAL NOT NULL,
                    `note` TEXT NOT NULL,
                    `status` TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_staff_shifts_employee_id` ON `ospos_staff_shifts` (`employee_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_staff_shifts_status` ON `ospos_staff_shifts` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_staff_shifts_clock_in` ON `ospos_staff_shifts` (`clock_in`)")

            // 7. One-Time PINs & Security Audit Logs
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_one_time_pins` (
                    `pin_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `pin_hash` TEXT NOT NULL,
                    `pin_preview` TEXT NOT NULL,
                    `pin_type` TEXT NOT NULL,
                    `used` INTEGER NOT NULL,
                    `used_by_employee_name` TEXT NOT NULL,
                    `used_for_action` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL,
                    `used_at` INTEGER
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ospos_one_time_pins_pin_hash` ON `ospos_one_time_pins` (`pin_hash`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_one_time_pins_used` ON `ospos_one_time_pins` (`used`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ospos_security_audit_logs` (
                    `log_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `action_type` TEXT NOT NULL,
                    `employee_id` INTEGER NOT NULL,
                    `employee_name` TEXT NOT NULL,
                    `reason` TEXT NOT NULL,
                    `amount_affected` REAL NOT NULL,
                    `approval_method` TEXT NOT NULL,
                    `reference_note` TEXT NOT NULL,
                    `created_at` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_security_audit_logs_action_type` ON `ospos_security_audit_logs` (`action_type`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_ospos_security_audit_logs_created_at` ON `ospos_security_audit_logs` (`created_at`)")
        }
    }
}
