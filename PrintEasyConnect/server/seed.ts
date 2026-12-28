import { db } from "./storage";
import { users, shops } from "@shared/schema";
import { eq } from "drizzle-orm";

async function seed() {
  console.log("🌱 Seeding database...");

  // Create a business user
  const existingUser = await db.select().from(users).where(eq(users.username, "fastprint"));
  let businessUser;

  if (existingUser.length === 0) {
    const result = await db.insert(users).values({
      username: "fastprint",
      password: "password123",
      role: "business",
      fullName: "FastPrint Campus",
    }).returning();
    businessUser = result[0];
    console.log("✅ Created business user");
  } else {
    businessUser = existingUser[0];
    console.log("✅ Business user already exists");
  }

  // Check if shops already exist
  const existingShops = await db.select().from(shops);
  
  if (existingShops.length === 0) {
    // Create sample shops
    const shopsData = [
      {
        ownerId: businessUser.id,
        name: "FastPrint Campus",
        location: "Student Union Building, Room 101",
        latitude: "40.7128",
        longitude: "-74.0060",
        priceColor: "5.00",
        priceBW: "1.50",
        status: "active",
        imageUrl: "https://images.unsplash.com/photo-1589829085413-56de8ae18c73?w=400",
        services: { binding: 15, staple: 2, lamination: 10, hole_punch: 1 },
        rushMultipliers: { standard: 1.0, express: 1.5, urgent: 2.0 },
        deliveryBaseRate: "20.00",
      },
      {
        ownerId: businessUser.id,
        name: "QuickCopy Downtown",
        location: "Main Street, Suite 205",
        latitude: "40.7589",
        longitude: "-73.9851",
        priceColor: "4.50",
        priceBW: "1.20",
        status: "active",
        imageUrl: "https://images.unsplash.com/photo-1589829085413-56de8ae18c73?w=400",
        services: { binding: 12, staple: 1.5, lamination: 8, hole_punch: 0.5 },
        rushMultipliers: { standard: 1.0, express: 1.5, urgent: 2.0 },
        deliveryBaseRate: "15.00",
      },
      {
        ownerId: businessUser.id,
        name: "PrintHub Express",
        location: "Tech Park, Building A",
        latitude: "40.7484",
        longitude: "-73.9857",
        priceColor: "5.50",
        priceBW: "1.80",
        status: "busy",
        imageUrl: "https://images.unsplash.com/photo-1589829085413-56de8ae18c73?w=400",
        services: { binding: 18, staple: 2.5, lamination: 12, hole_punch: 1.2 },
        rushMultipliers: { standard: 1.0, express: 1.6, urgent: 2.2 },
        deliveryBaseRate: "25.00",
      },
    ];

    for (const shopData of shopsData) {
      await db.insert(shops).values(shopData);
    }

    console.log("✅ Created sample shops");
  } else {
    console.log("✅ Shops already exist");
  }

  console.log("🎉 Seeding complete!");
}

seed().catch((error) => {
  console.error("❌ Seeding failed:", error);
  process.exit(1);
});
