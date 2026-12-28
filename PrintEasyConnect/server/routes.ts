import type { Express } from "express";
import { createServer, type Server } from "http";
import { storage } from "./storage";
import { insertShopSchema, insertOrderSchema, insertOrderItemSchema, insertChatMessageSchema, insertReviewSchema } from "@shared/schema";
import multer from "multer";
import { z } from "zod";

// File upload configuration
const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 50 * 1024 * 1024 }, // 50MB limit
});

// Document analysis helper (simplified - would use actual PDF parsing in production)
function analyzeDocument(file: Express.Multer.File) {
  // Mock analysis - in production, use pdf-parse or similar
  const totalPages = Math.floor(Math.random() * 20) + 1;
  const colorPages = Math.floor(totalPages * Math.random());
  const bwPages = totalPages - colorPages;

  return {
    fileName: file.originalname,
    totalPages,
    colorPages,
    bwPages,
    fileSize: file.size,
    mimeType: file.mimetype,
  };
}

// Pricing engine
function calculatePricing(params: {
  shop: any;
  totalPages: number;
  colorPages: number;
  bwPages: number;
  copies: number;
  finishing: any;
  deliveryMethod: string;
  distance?: number;
  urgency: string;
}) {
  const { shop, totalPages, colorPages, bwPages, copies, finishing, deliveryMethod, distance = 0, urgency } = params;

  // 1. Printing Cost
  const printingCost = (colorPages * parseFloat(shop.priceColor) + bwPages * parseFloat(shop.priceBW)) * copies;

  // 2. Finishing Cost
  let finishingCost = 0;
  const services = shop.services || {};
  if (finishing.binding) finishingCost += (services.binding || 15) * copies;
  if (finishing.staple) finishingCost += (services.staple || 2) * copies;
  if (finishing.lamination) finishingCost += (services.lamination || 10) * copies;
  if (finishing.hole_punch) finishingCost += (services.hole_punch || 1) * copies;

  // 3. Delivery Cost (exponential falloff)
  let deliveryCost = 0;
  if (deliveryMethod === "delivery") {
    const baseRate = parseFloat(shop.deliveryBaseRate || "20");
    const gradient = 0.1;
    const quantity = totalPages * copies;
    deliveryCost = Math.max(10, baseRate * distance * Math.exp(-gradient * quantity / 100));
  }

  // 4. Rush Multiplier
  const rushMultipliers = shop.rushMultipliers || { standard: 1.0, express: 1.5, urgent: 2.0 };
  const rushMultiplier = rushMultipliers[urgency] || 1.0;

  // 5. Total before commission
  const subtotal = (printingCost + finishingCost + deliveryCost) * rushMultiplier;

  // 6. Platform Fee (10% commission)
  const platformFee = subtotal * 0.1;

  // 7. Final total
  const total = subtotal;
  const shopPayout = total - platformFee;

  return {
    costPrinting: printingCost.toFixed(2),
    costFinishing: finishingCost.toFixed(2),
    costDelivery: deliveryCost.toFixed(2),
    rushMultiplier: rushMultiplier.toFixed(2),
    platformFee: platformFee.toFixed(2),
    total: total.toFixed(2),
    shopPayout: shopPayout.toFixed(2),
  };
}

export async function registerRoutes(app: Express): Promise<Server> {
  // ===== SHOPS =====
  
  // Get all shops
  app.get("/api/shops", async (req, res) => {
    try {
      const shops = await storage.getShops();
      res.json(shops);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Get shop by ID
  app.get("/api/shops/:id", async (req, res) => {
    try {
      const shop = await storage.getShop(req.params.id);
      if (!shop) {
        return res.status(404).json({ message: "Shop not found" });
      }
      res.json(shop);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Create shop
  app.post("/api/shops", async (req, res) => {
    try {
      const validated = insertShopSchema.parse(req.body);
      const shop = await storage.createShop(validated);
      res.status(201).json(shop);
    } catch (error: any) {
      res.status(400).json({ message: error.message });
    }
  });

  // Update shop
  app.patch("/api/shops/:id", async (req, res) => {
    try {
      const shop = await storage.updateShop(req.params.id, req.body);
      if (!shop) {
        return res.status(404).json({ message: "Shop not found" });
      }
      res.json(shop);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // ===== DOCUMENT ANALYSIS =====
  
  // Analyze uploaded document
  app.post("/api/analyze", upload.single("file"), async (req, res) => {
    try {
      if (!req.file) {
        return res.status(400).json({ message: "No file uploaded" });
      }

      const analysis = analyzeDocument(req.file);
      res.json(analysis);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // ===== PRICING =====
  
  // Calculate pricing for an order
  app.post("/api/pricing/calculate", async (req, res) => {
    try {
      const { shopId, totalPages, colorPages, bwPages, copies, finishing, deliveryMethod, distance, urgency } = req.body;

      const shop = await storage.getShop(shopId);
      if (!shop) {
        return res.status(404).json({ message: "Shop not found" });
      }

      const pricing = calculatePricing({
        shop,
        totalPages,
        colorPages,
        bwPages,
        copies,
        finishing,
        deliveryMethod,
        distance,
        urgency,
      });

      res.json(pricing);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // ===== ORDERS =====
  
  // Get orders for a user
  app.get("/api/orders", async (req, res) => {
    try {
      const userId = req.query.userId as string;
      const userRole = req.query.userRole as string;

      if (!userId || !userRole) {
        return res.status(400).json({ message: "userId and userRole are required" });
      }

      const orders = await storage.getOrders(userId, userRole);
      res.json(orders);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Get order by ID with items
  app.get("/api/orders/:id", async (req, res) => {
    try {
      const order = await storage.getOrder(req.params.id);
      if (!order) {
        return res.status(404).json({ message: "Order not found" });
      }

      const items = await storage.getOrderItems(order.id);
      res.json({ ...order, items });
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Create order
  app.post("/api/orders", async (req, res) => {
    try {
      const { order, items } = req.body;

      const validated = insertOrderSchema.parse(order);
      const createdOrder = await storage.createOrder(validated);

      // Create order items
      const createdItems = [];
      for (const item of items) {
        const validatedItem = insertOrderItemSchema.parse({ ...item, orderId: createdOrder.id });
        const createdItem = await storage.createOrderItem(validatedItem);
        createdItems.push(createdItem);
      }

      res.status(201).json({ ...createdOrder, items: createdItems });
    } catch (error: any) {
      res.status(400).json({ message: error.message });
    }
  });

  // Update order
  app.patch("/api/orders/:id", async (req, res) => {
    try {
      const order = await storage.updateOrder(req.params.id, req.body);
      if (!order) {
        return res.status(404).json({ message: "Order not found" });
      }
      res.json(order);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Update order status
  app.patch("/api/orders/:id/status", async (req, res) => {
    try {
      const { status } = req.body;
      if (!status) {
        return res.status(400).json({ message: "Status is required" });
      }

      const order = await storage.updateOrderStatus(req.params.id, status);
      if (!order) {
        return res.status(404).json({ message: "Order not found" });
      }

      res.json(order);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Generate pickup code
  app.post("/api/orders/:id/pickup-code", async (req, res) => {
    try {
      const code = await storage.generatePickupCode(req.params.id);
      res.json({ pickupCode: code });
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Upload proof of print
  app.post("/api/orders/:id/proof", upload.single("proof"), async (req, res) => {
    try {
      if (!req.file) {
        return res.status(400).json({ message: "No proof image uploaded" });
      }

      // In production, upload to storage service (S3, etc.)
      const proofUrl = `/uploads/proof/${req.params.id}_${Date.now()}.jpg`;

      const order = await storage.updateOrder(req.params.id, {
        proofImageUrl: proofUrl,
        status: "printed",
      });

      if (!order) {
        return res.status(404).json({ message: "Order not found" });
      }

      res.json({ proofImageUrl: proofUrl });
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // ===== CHAT MESSAGES =====
  
  // Get chat messages for an order
  app.get("/api/orders/:orderId/messages", async (req, res) => {
    try {
      const messages = await storage.getChatMessages(req.params.orderId);
      res.json(messages);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Create chat message
  app.post("/api/orders/:orderId/messages", async (req, res) => {
    try {
      const validated = insertChatMessageSchema.parse({
        ...req.body,
        orderId: req.params.orderId,
      });

      const message = await storage.createChatMessage(validated);
      res.status(201).json(message);
    } catch (error: any) {
      res.status(400).json({ message: error.message });
    }
  });

  // ===== REVIEWS =====
  
  // Get reviews for a shop
  app.get("/api/shops/:shopId/reviews", async (req, res) => {
    try {
      const reviews = await storage.getReviews(req.params.shopId);
      res.json(reviews);
    } catch (error: any) {
      res.status(500).json({ message: error.message });
    }
  });

  // Create review
  app.post("/api/reviews", async (req, res) => {
    try {
      const validated = insertReviewSchema.parse(req.body);
      const review = await storage.createReview(validated);
      res.status(201).json(review);
    } catch (error: any) {
      res.status(400).json({ message: error.message });
    }
  });

  const httpServer = createServer(app);
  return httpServer;
}
