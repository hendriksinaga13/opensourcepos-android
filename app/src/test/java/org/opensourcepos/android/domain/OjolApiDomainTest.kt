package org.opensourcepos.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opensourcepos.android.data.remote.OkHttpOjolApiClient
import org.opensourcepos.android.domain.model.OjolOrderStatus
import org.opensourcepos.android.domain.model.OjolRejectReason

class OjolApiDomainTest {

    @Test
    fun parseOrdersJsonHandlesObjectWrapperAndModifiersArray() {
        val rawJson = """
            {
              "orders": [
                {
                  "external_order_id": "GF-2026-0001",
                  "channel_code": "GOFOOD",
                  "short_order_code": "GF-8821",
                  "customer_name": "Budi",
                  "driver_name": "Agus",
                  "driver_phone": "08123456789",
                  "pickup_pin": "4321",
                  "order_note": "Minta sendok 2",
                  "items": [
                    {
                      "sku": "MENU-01",
                      "name": "Nasi Goreng Spesial",
                      "quantity": 2,
                      "unit_price": 36000,
                      "modifiers": [{"name": "Pedas"}, {"name": "Ekstra Telur"}],
                      "note": "Tanpa daun bawang"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val orders = OkHttpOjolApiClient.parseOrdersJson(rawJson, "GOFOOD")
        assertEquals(1, orders.size)
        val order = orders[0]
        assertEquals("GF-2026-0001", order.externalOrderId)
        assertEquals("GOFOOD", order.channelCode)
        assertEquals("GF-8821", order.shortOrderCode)
        assertEquals("4321", order.pickupPin)
        assertEquals(1, order.items.size)
        assertEquals("Pedas, Ekstra Telur", order.items[0].modifiersSummary)
        assertEquals("Tanpa daun bawang", order.items[0].itemNote)
    }

    @Test
    fun parseOrdersJsonHandlesTopLevelArrayAndSkipsInvalidEntries() {
        val rawJson = """
            [
              {
                "order_id": "GR-100",
                "items": [{"item_name": "Es Kopi Susu", "quantity": 1, "unit_price": 24000, "modifiers_summary": "Less Ice"}]
              },
              {
                "order_id": "",
                "items": []
              }
            ]
        """.trimIndent()

        val orders = OkHttpOjolApiClient.parseOrdersJson(rawJson, "GRABFOOD")
        assertEquals(1, orders.size)
        assertEquals("GRABFOOD", orders[0].channelCode)
        assertEquals("Less Ice", orders[0].items[0].modifiersSummary)
    }

    @Test
    fun ojolStatusAndRejectReasonEnumsResolveProperly() {
        assertTrue(OjolOrderStatus.NEW.isActive())
        assertTrue(OjolOrderStatus.ACCEPTED.isActive())
        assertTrue(OjolOrderStatus.READY_FOR_PICKUP.isActive())
        assertEquals(OjolOrderStatus.COMPLETED, OjolOrderStatus.fromCode("completed"))
        assertEquals(OjolRejectReason.OUT_OF_STOCK, OjolRejectReason.fromCode("OUT_OF_STOCK"))
    }
}
