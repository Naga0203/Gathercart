import React, { useState, useEffect } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  Clock,
  Truck,
  Store,
  CheckCircle2,
  Package,
  Sparkles,
  XCircle,
  ShieldCheck,
} from 'lucide-react';
import {
  Breadcrumb,
  Badge,
  Button,
  Card,
  Alert,
  Skeleton,
} from '../../components/common';
import { orderService } from '../../services/orderService';
import { batchService } from '../../services/batchService';
import { CancelOrderModal } from '../../components/orders/CancelOrderModal';
import { getApiErrorMessage } from '../../utils/apiError';
import type { Order } from '../../types/order';
import type { BatchParticipant } from '../../types/batch';

const COOP_VPA = 'coop.saurashtra@okhdfcbank';

export const OrderDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const isPledge = searchParams.get('type') === 'pledge';

  const isValidId = Boolean(id && /^\d+$/.test(id));
  const [order, setOrder] = useState<Order | null>(null);
  const [pledge, setPledge] = useState<BatchParticipant | null>(null);
  const [isLoading, setIsLoading] = useState(isValidId);
  const [loadError, setLoadError] = useState<string | null>(isValidId ? null : 'Invalid order reference.');
  const [isCancelModalOpen, setIsCancelModalOpen] = useState(false);

  const [utrNumber, setUtrNumber] = useState('');
  const [utrError, setUtrError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [isVerifying, setIsVerifying] = useState(false);

  useEffect(() => {
    let ignore = false;
    if (!id || !/^\d+$/.test(id)) {
      return;
    }

    const request = isPledge
      ? batchService.getPledgeById(id).then((data) => {
        if (!ignore) {
          setPledge(data);
          setOrder(null);
          setLoadError(null);
        }
      })
      : orderService.getOrderById(id).then((data) => {
        if (!ignore) {
          setOrder(data);
          setPledge(null);
          setLoadError(null);
        }
      });

    request
      .catch((err: unknown) => {
        if (!ignore) {
          setLoadError(getApiErrorMessage(err, 'Unable to load details. Please try again.'));
        }
      })
      .finally(() => {
        if (!ignore) setIsLoading(false);
      });

    return () => {
      ignore = true;
    };
  }, [id, isPledge]);

  const handleCopyVpa = () => {
    navigator.clipboard?.writeText(COOP_VPA);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = utrNumber.trim();
    if (!/^\d{12}$/.test(cleaned)) {
      setUtrError('Please enter a valid 12-digit numeric UPI UTR reference.');
      return;
    }

    setUtrError(null);
    setIsVerifying(true);
    try {
      if (isPledge && pledge) {
        const updated = await batchService.submitPledgePayment(pledge.id, cleaned);
        setPledge(updated);
        navigate(`/orders/${updated.id}/pickup-token?type=pledge`);
      } else if (order) {
        const updated = await orderService.submitUtrPayment(order.id, cleaned);
        setOrder(updated);
        navigate(`/orders/${updated.id}/pickup-token`);
      }
    } catch (err: unknown) {
      setUtrError(getApiErrorMessage(err, 'Failed to verify UTR reference.'));
    } finally {
      setIsVerifying(false);
    }
  };

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-8 w-64" />
        <Skeleton className="h-32 w-full rounded-2xl" />
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
          <Skeleton className="lg:col-span-8 h-64 rounded-2xl" />
          <Skeleton className="lg:col-span-4 h-64 rounded-2xl" />
        </div>
      </div>
    );
  }

  if (loadError || (!order && !pledge)) {
    return (
      <div className="space-y-6 max-w-2xl mx-auto py-8">
        <Alert variant="error" title="Unable to Load Details">
          {loadError || 'This order or pledge could not be found.'}
        </Alert>
        <Link to="/orders">
          <Button variant="outline" leftIcon={<ArrowLeft className="w-4 h-4" />}>
            Back to My Orders
          </Button>
        </Link>
      </div>
    );
  }

  const renderUtrForm = (pickupRoute: string, isVerified: boolean, verifiedUtr?: string, pickupPin?: string) => {
    if (isVerified) {
      return (
        <div className="space-y-3 text-xs">
          <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800 space-y-1.5">
            <div className="flex items-center gap-1.5 font-bold text-emerald-800 dark:text-emerald-300">
              <ShieldCheck className="w-4 h-4 text-emerald-600" />
              <span>UPI Payment Verified</span>
            </div>
            {verifiedUtr && (
              <div className="font-mono text-slate-600 dark:text-slate-300">UTR: {verifiedUtr}</div>
            )}
            {pickupPin && (
              <div className="font-mono font-bold text-indigo-700 dark:text-indigo-300">
                Pickup PIN: {pickupPin}
              </div>
            )}
          </div>
          <Link to={pickupRoute} className="block">
            <Button variant="primary" size="sm" className="w-full">
              View Digital Pickup Pass →
            </Button>
          </Link>
        </div>
      );
    }

    return (
      <form onSubmit={handleVerify} className="space-y-3">
        <p className="text-[11px] text-slate-500 leading-relaxed">
          Transfer via any UPI app to the co-op VPA and submit your 12-digit UTR to unlock your pickup pass.
        </p>

        <div className="p-2.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 flex items-center justify-between text-xs">
          <span className="font-mono text-slate-700 dark:text-slate-300">{COOP_VPA}</span>
          <button
            type="button"
            onClick={handleCopyVpa}
            className="text-emerald-600 hover:text-emerald-700 text-[11px] font-bold cursor-pointer"
          >
            {copied ? 'Copied!' : 'Copy VPA'}
          </button>
        </div>

        {utrError && (
          <Alert variant="error" className="text-xs" onDismiss={() => setUtrError(null)}>
            {utrError}
          </Alert>
        )}

        <div className="space-y-2">
          <label htmlFor="utr-input" className="text-xs font-semibold text-slate-700 dark:text-slate-300 block">
            12-Digit UPI Reference (UTR):
          </label>
          <input
            id="utr-input"
            type="text"
            inputMode="numeric"
            maxLength={12}
            value={utrNumber}
            onChange={(e) => setUtrNumber(e.target.value.replace(/\D/g, ''))}
            placeholder="e.g. 429810239410"
            className="w-full text-xs px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-slate-900 dark:text-white font-mono"
          />
          <Button type="submit" variant="primary" size="sm" className="w-full" disabled={isVerifying}>
            {isVerifying ? 'Verifying...' : 'Submit UTR & Get Pickup Pass'}
          </Button>
        </div>
      </form>
    );
  };

  if (pledge) {
    const isPaid = pledge.status === 'PAID';
    const isPendingPayment = pledge.status === 'PAYMENT_PENDING';

    return (
      <div className="space-y-6 animate-in fade-in duration-300">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-200 dark:border-slate-800 pb-3">
          <Breadcrumb
            items={[
              { label: 'My Orders', href: '/orders' },
              { label: `Pledge #${pledge.commitmentCode}` },
            ]}
          />
          <Link
            to="/orders"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 dark:text-slate-300 hover:text-emerald-700 dark:hover:text-emerald-400 self-start sm:self-auto"
          >
            <ArrowLeft className="w-3.5 h-3.5" />
            <span>Back to My Orders</span>
          </Link>
        </div>

        <div className="rounded-2xl border border-emerald-200 dark:border-emerald-800 bg-emerald-50/60 dark:bg-emerald-950/40 p-5 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <Badge
                variant={isPaid ? 'green' : isPendingPayment ? 'amber' : pledge.status === 'CANCELLED' ? 'red' : 'blue'}
                size="sm"
              >
                PLEDGE {pledge.status.replace('_', ' ')}
              </Badge>
              {pledge.batchCode && (
                <Badge variant="gray" size="sm">Batch #{pledge.batchCode}</Badge>
              )}
              <span className="text-[11px] text-slate-500">
                Pledged on {new Date(pledge.pledgedAt).toLocaleDateString('en-IN', { dateStyle: 'medium' })}
              </span>
            </div>
            <h1 className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white">
              Commitment #{pledge.commitmentCode}
            </h1>
            <p className="text-xs text-slate-600 dark:text-slate-300">
              Collection at Madhapur Community Hub – Gate 1 (Near Cyber Towers, Hyderabad).
            </p>
          </div>

          <div className="text-right flex-shrink-0 bg-white dark:bg-slate-900 p-3.5 rounded-xl border border-emerald-200 dark:border-emerald-800 w-full sm:w-auto">
            <div className="text-[10px] uppercase font-bold text-slate-400">Batch Share Total</div>
            <div className="text-2xl font-black text-emerald-800 dark:text-emerald-400 font-mono">
              ₹{pledge.totalAmount.toLocaleString('en-IN')}
            </div>
            <div className="text-[10px] text-emerald-600 font-semibold">
              Saved ₹{pledge.savings.toLocaleString('en-IN')} vs MRP
            </div>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
          <div className="lg:col-span-8 space-y-6">
            <Card padding="md" className="space-y-4">
              <h2 className="text-sm font-bold text-slate-900 dark:text-white border-b border-slate-100 dark:border-slate-800 pb-2 flex items-center gap-2">
                <Package className="w-4 h-4 text-emerald-600" />
                <span>Pledged Item</span>
              </h2>
              <div className="flex items-start gap-4">
                <div className="w-16 h-16 rounded-xl bg-slate-100 dark:bg-slate-800 overflow-hidden flex-shrink-0 border border-slate-200 dark:border-slate-700">
                  <img
                    src={pledge.productImageUrl || 'https://images.unsplash.com/photo-1586201375761-83865001e31c?auto=format&fit=crop&w=400&q=80'}
                    alt={pledge.productName || 'Batch product'}
                    className="w-full h-full object-cover"
                  />
                </div>
                <div className="flex-1">
                  <div className="flex items-center justify-between">
                    <h4 className="text-sm font-bold text-slate-900 dark:text-white">
                      {pledge.productName || `Batch #${pledge.batchCode || pledge.groupPurchaseId}`}
                    </h4>
                    <span className="text-sm font-bold text-slate-900 dark:text-white">
                      ₹{pledge.totalAmount.toLocaleString('en-IN')}
                    </span>
                  </div>
                  <div className="text-xs text-slate-500 mt-0.5">
                    {pledge.quantity} {pledge.unitLabel || 'units'} × ₹{pledge.unitPrice.toLocaleString('en-IN')}
                  </div>
                </div>
              </div>
            </Card>

            <Card padding="md" className="space-y-3">
              <h3 className="text-sm font-bold text-slate-900 dark:text-white border-b border-slate-100 dark:border-slate-800 pb-2 flex items-center gap-2">
                <Store className="w-4 h-4 text-emerald-600" />
                <span>Fulfillment &amp; Handover</span>
              </h3>
              <div className="text-xs space-y-1 text-slate-600 dark:text-slate-300">
                <div className="font-semibold text-slate-800 dark:text-slate-200">
                  Madhapur Community Hub – Gate 1 (Hyderabad)
                </div>
                <div>Near Cyber Towers Main Gate, Madhapur, Hyderabad – 500081</div>
                <div className="text-emerald-700 dark:text-emerald-400 font-medium">
                  Free Collective Hub Pickup upon batch lock &amp; dispatch
                </div>
              </div>
            </Card>
          </div>

          <div className="lg:col-span-4 space-y-6">
            <Card padding="md" className="space-y-3">
              <h3 className="text-sm font-bold text-slate-900 dark:text-white border-b border-slate-100 dark:border-slate-800 pb-2">
                Price Breakdown
              </h3>
              <div className="space-y-2 text-xs">
                <div className="flex justify-between text-slate-600 dark:text-slate-400">
                  <span>Catalog MRP Total:</span>
                  <span className="font-semibold text-slate-900 dark:text-slate-200">
                    ₹{pledge.mrpTotal.toLocaleString('en-IN')}
                  </span>
                </div>
                <div className="flex justify-between text-emerald-700 dark:text-emerald-400 font-medium">
                  <span className="flex items-center gap-1">
                    <Sparkles className="w-3.5 h-3.5" />
                    <span>Group Mill Savings:</span>
                  </span>
                  <span className="font-bold">- ₹{pledge.savings.toLocaleString('en-IN')}</span>
                </div>
                <div className="pt-2 border-t border-slate-200 dark:border-slate-800 flex justify-between items-baseline font-bold text-sm text-slate-900 dark:text-white">
                  <span>Total Payable:</span>
                  <span className="text-lg font-black">₹{pledge.totalAmount.toLocaleString('en-IN')}</span>
                </div>
              </div>
            </Card>

            <Card padding="md" className="space-y-3 bg-slate-50 dark:bg-slate-800/40 border border-slate-200 dark:border-slate-700">
              <div className="flex items-center gap-2">
                <Clock className="w-4 h-4 text-emerald-600" />
                <h4 className="text-xs font-bold text-slate-800 dark:text-slate-200">
                  Payment &amp; Settlement
                </h4>
              </div>
              {pledge.status === 'ACTIVE' ? (
                <div className="space-y-3 text-xs text-slate-600 dark:text-slate-300">
                  <p className="leading-relaxed">
                    Zero advance payment due today. Once this batch meets its target quota, UPI UTR verification opens here automatically.
                  </p>
                  <Link to={`/offers/${pledge.productId ?? pledge.groupPurchaseId}`} className="block">
                    <Button variant="outline" size="sm" className="w-full">
                      View Batch Progress →
                    </Button>
                  </Link>
                </div>
              ) : pledge.status === 'CANCELLED' || pledge.status === 'RELEASED' ? (
                <p className="text-xs text-slate-500">
                  This pledge is {pledge.status.toLowerCase()} and no payment is due.
                </p>
              ) : (
                renderUtrForm(
                  `/orders/${pledge.id}/pickup-token?type=pledge`,
                  isPaid,
                  pledge.utrReference,
                  pledge.pickupPin
                )
              )}
            </Card>
          </div>
        </div>
      </div>
    );
  }

  // Guaranteed non-null order below
  const currentOrder = order!;
  const isOrderPaid = currentOrder.paymentStatus === 'VERIFIED' || currentOrder.paymentStatus === 'PAID';

  return (
    <div className="space-y-6 animate-in fade-in duration-300">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-200 dark:border-slate-800 pb-3">
        <Breadcrumb
          items={[
            { label: 'My Orders', href: '/orders' },
            { label: `Order #${currentOrder.orderNumber}` },
          ]}
        />

        <Link
          to="/orders"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 dark:text-slate-300 hover:text-emerald-700 dark:hover:text-emerald-400 self-start sm:self-auto"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Back to My Orders</span>
        </Link>
      </div>

      <div className="rounded-2xl border border-emerald-200 dark:border-emerald-800 bg-emerald-50/60 dark:bg-emerald-950/40 p-5 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
        <div className="space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <Badge
              variant={
                currentOrder.status === 'PLACED'
                  ? 'green'
                  : currentOrder.status === 'CONFIRMED'
                    ? 'blue'
                    : currentOrder.status === 'CANCELLED'
                      ? 'red'
                      : 'gray'
              }
              size="sm"
            >
              ORDER {currentOrder.status}
            </Badge>
            <Badge variant={currentOrder.fulfillmentType === 'STORE_PICKUP' ? 'green' : 'blue'} size="sm">
              {currentOrder.fulfillmentType === 'STORE_PICKUP' ? 'Free Hub Pickup' : 'Home Delivery'}
            </Badge>
            <span className="text-[11px] text-slate-500">
              Placed on {new Date(currentOrder.createdAt).toLocaleDateString('en-IN', { dateStyle: 'medium' })}
            </span>
          </div>
          <h1 className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white">
            Order #{currentOrder.orderNumber}
          </h1>
          <p className="text-xs text-slate-600 dark:text-slate-300">
            {currentOrder.fulfillmentType === 'STORE_PICKUP'
              ? 'Ready for pickup at Madhapur Community Hub – Gate 1 (Near Cyber Towers, Hyderabad).'
              : `Doorstep delivery scheduled to ${currentOrder.deliveryAddress || 'your address'}.`}
          </p>
        </div>

        <div className="flex flex-col items-end gap-2 self-stretch sm:self-auto">
          <div className="text-right flex-shrink-0 bg-white dark:bg-slate-900 p-3.5 rounded-xl border border-emerald-200 dark:border-emerald-800 w-full sm:w-auto">
            <div className="text-[10px] uppercase font-bold text-slate-400">Total Amount</div>
            <div className="text-2xl font-black text-emerald-800 dark:text-emerald-400 font-mono">
              ₹{currentOrder.finalTotal.toLocaleString('en-IN')}
            </div>
            <div className="text-[10px] text-emerald-600 font-semibold">
              Saved ₹{currentOrder.discountAmount.toLocaleString('en-IN')} with bulk wholesale discount
            </div>
          </div>

          {(currentOrder.status === 'PLACED' || currentOrder.status === 'CONFIRMED') && (
            <Button
              variant="outline"
              size="sm"
              onClick={() => setIsCancelModalOpen(true)}
              className="text-rose-600 hover:text-rose-700 hover:border-rose-300 dark:text-rose-400 w-full sm:w-auto"
              leftIcon={<XCircle className="w-3.5 h-3.5" />}
            >
              Cancel Order
            </Button>
          )}
        </div>
      </div>

      {currentOrder.status === 'CANCELLED' && (
        <div className="rounded-2xl border border-rose-200 dark:border-rose-900 bg-rose-50/80 dark:bg-rose-950/40 p-5 space-y-2.5 text-rose-900 dark:text-rose-200">
          <div className="flex items-center gap-2 font-bold text-sm">
            <XCircle className="w-5 h-5 text-rose-600 dark:text-rose-400" />
            <span>Order Cancelled &amp; Refund Initiated</span>
          </div>
          <p className="text-xs text-rose-800 dark:text-rose-300">
            This order was cancelled{' '}
            {currentOrder.cancelledAt
              ? `on ${new Date(currentOrder.cancelledAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}`
              : ''}
            . Reason: <span className="font-semibold italic">"{currentOrder.cancellationReason || 'Customer requested cancellation'}"</span>
          </p>
          <div className="pt-2 border-t border-rose-200/80 dark:border-rose-800/80 flex flex-wrap items-center gap-4 text-xs font-semibold">
            <span>Order Total: ₹{currentOrder.finalTotal.toLocaleString('en-IN')}</span>
            <span>
              Cancellation Fee:{' '}
              {currentOrder.cancellationFee && currentOrder.cancellationFee > 0
                ? `₹${currentOrder.cancellationFee.toFixed(2)}`
                : '₹0.00 (Free)'}
            </span>
            <span className="text-emerald-700 dark:text-emerald-400 font-bold text-sm">
              Net Refund: ₹{(currentOrder.refundAmount !== undefined ? currentOrder.refundAmount : currentOrder.finalTotal).toLocaleString('en-IN')}
            </span>
            <span className="text-slate-500 text-[11px] font-normal">
              Payment Status: {currentOrder.paymentStatus || 'REFUNDED'}
            </span>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        <div className="lg:col-span-8 space-y-6">
          <Card padding="md" className="space-y-4">
            <h2 className="text-sm font-bold text-slate-900 dark:text-white border-b border-slate-100 dark:border-slate-800 pb-2 flex items-center gap-2">
              <Package className="w-4 h-4 text-emerald-600" />
              <span>Ordered Items ({currentOrder.items.length})</span>
            </h2>

            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {currentOrder.items.map((item) => (
                <div key={item.id} className="py-4 flex items-start gap-4 first:pt-0 last:pb-0">
                  <div className="w-16 h-16 rounded-xl bg-slate-100 dark:bg-slate-800 overflow-hidden flex-shrink-0 border border-slate-200 dark:border-slate-700">
                    <img
                      src={item.imageUrl || 'https://images.unsplash.com/photo-1586201375761-83865001e31c?auto=format&fit=crop&w=400&q=80'}
                      alt={item.productName}
                      className="w-full h-full object-cover"
                    />
                  </div>
                  <div className="flex-1">
                    <div className="flex items-center justify-between">
                      <h4 className="text-sm font-bold text-slate-900 dark:text-white">
                        {item.productName}
                      </h4>
                      <div className="text-right">
                        <span className="text-sm font-bold text-slate-900 dark:text-white">
                          ₹{item.itemSubtotal.toLocaleString('en-IN')}
                        </span>
                      </div>
                    </div>
                    <div className="text-xs text-slate-500 mt-0.5">
                      {item.quantity} {item.unitLabel || 'units'} × ₹{item.appliedUnitPrice.toLocaleString('en-IN')}
                      {item.mrpUnitPrice > item.appliedUnitPrice && (
                        <span className="line-through text-slate-400 ml-1.5">
                          ₹{item.mrpUnitPrice.toLocaleString('en-IN')}
                        </span>
                      )}
                    </div>
                    {item.savingsPercent > 0 && (
                      <div className="mt-1">
                        <Badge variant="green" size="sm">
                          {item.savingsPercent}% Bulk Discount Applied • Save ₹{item.savingsAmount.toLocaleString('en-IN')}
                        </Badge>
                      </div>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </Card>

          <Card padding="md" className="space-y-3">
            <h3 className="text-sm font-bold text-slate-900 dark:text-white border-b border-slate-100 dark:border-slate-800 pb-2 flex items-center gap-2">
              {currentOrder.fulfillmentType === 'STORE_PICKUP' ? (
                <Store className="w-4 h-4 text-emerald-600" />
              ) : (
                <Truck className="w-4 h-4 text-blue-600" />
              )}
              <span>Fulfillment &amp; Handover</span>
            </h3>

            {currentOrder.fulfillmentType === 'STORE_PICKUP' ? (
              <div className="text-xs space-y-1 text-slate-600 dark:text-slate-300">
                <div className="font-semibold text-slate-800 dark:text-slate-200">
                  Madhapur Community Hub – Gate 1 (Hyderabad)
                </div>
                <div>Near Cyber Towers Main Gate, Madhapur, Hyderabad – 500081</div>
                <div className="text-emerald-700 dark:text-emerald-400 font-medium">
                  Pickup Window: Thursday 4:00 PM – 7:00 PM (100% Free Store Pickup)
                </div>
              </div>
            ) : (
              <div className="text-xs space-y-1 text-slate-600 dark:text-slate-300">
                <div className="font-semibold text-slate-800 dark:text-slate-200">
                  Home Delivery Address:
                </div>
                <div className="bg-slate-50 dark:bg-slate-800/60 p-2.5 rounded-lg border border-slate-200 dark:border-slate-700">
                  {currentOrder.deliveryAddress || 'Address on file'}
                </div>
                <div className="text-blue-700 dark:text-blue-400 font-medium pt-1">
                  Logistics Surcharge: ₹{currentOrder.deliveryFee.toLocaleString('en-IN')} (based on weight and quantity)
                </div>
              </div>
            )}
          </Card>
        </div>

        <div className="lg:col-span-4 space-y-6">
          <Card padding="md" className="space-y-4">
            <h3 className="text-sm font-bold text-slate-900 dark:text-white border-b border-slate-100 dark:border-slate-800 pb-2">
              Price Breakdown
            </h3>

            <div className="space-y-2.5 text-xs">
              <div className="flex justify-between text-slate-600 dark:text-slate-400">
                <span>Catalog MRP Total:</span>
                <span className="font-semibold text-slate-900 dark:text-slate-200">
                  ₹{currentOrder.mrpSubtotal.toLocaleString('en-IN')}
                </span>
              </div>

              <div className="flex justify-between text-emerald-700 dark:text-emerald-400 font-medium">
                <span className="flex items-center gap-1">
                  <Sparkles className="w-3.5 h-3.5" />
                  <span>Volume Bulk Discount:</span>
                </span>
                <span className="font-bold">
                  - ₹{currentOrder.discountAmount.toLocaleString('en-IN')}
                </span>
              </div>

              <div className="flex justify-between text-slate-600 dark:text-slate-400">
                <span>
                  {currentOrder.fulfillmentType === 'STORE_PICKUP' ? 'Store Pickup Fee:' : 'Delivery Surcharge:'}
                </span>
                <span className="font-semibold text-emerald-600">
                  {currentOrder.deliveryFee === 0 ? 'FREE' : `₹${currentOrder.deliveryFee.toLocaleString('en-IN')}`}
                </span>
              </div>

              <div className="pt-2 border-t border-slate-200 dark:border-slate-800 flex justify-between items-baseline font-bold text-sm text-slate-900 dark:text-white">
                <span>{currentOrder.status === 'CANCELLED' ? 'Order Total:' : 'Total Payable:'}</span>
                <span className="text-lg font-black">
                  ₹{currentOrder.finalTotal.toLocaleString('en-IN')}
                </span>
              </div>

              {currentOrder.status === 'CANCELLED' && (
                <>
                  <div className="flex justify-between text-xs text-amber-600 dark:text-amber-400">
                    <span>Cancellation Fee:</span>
                    <span className="font-semibold">
                      {currentOrder.cancellationFee && currentOrder.cancellationFee > 0
                        ? `- ₹${currentOrder.cancellationFee.toFixed(2)}`
                        : '₹0.00 (Free)'}
                    </span>
                  </div>

                  <div className="pt-1.5 border-t border-dashed border-slate-200 dark:border-slate-800 flex justify-between items-baseline font-bold text-sm text-emerald-700 dark:text-emerald-400">
                    <span>Net Refund:</span>
                    <span className="text-lg font-black font-mono">
                      ₹{(currentOrder.refundAmount !== undefined ? currentOrder.refundAmount : currentOrder.finalTotal).toLocaleString('en-IN')}
                    </span>
                  </div>
                </>
              )}
            </div>
          </Card>

          <Card padding="md" className="space-y-3 bg-slate-50 dark:bg-slate-800/40 border border-slate-200 dark:border-slate-700">
            <div className="flex items-center gap-2">
              <CheckCircle2 className="w-4 h-4 text-emerald-600" />
              <h4 className="text-xs font-bold text-slate-800 dark:text-slate-200">
                Payment &amp; Settlement
              </h4>
            </div>

            {currentOrder.status === 'CANCELLED' ? (
              <div className="text-xs space-y-1.5 text-slate-700 dark:text-slate-300">
                <div className="font-bold text-rose-700 dark:text-rose-400">
                  Status: {currentOrder.paymentStatus || 'REFUNDED'}
                </div>
                <p className="text-[11px] text-slate-500 leading-relaxed">
                  Refund of ₹{(currentOrder.refundAmount !== undefined ? currentOrder.refundAmount : currentOrder.finalTotal).toLocaleString('en-IN')} has been authorized to your original payment channel.
                </p>
              </div>
            ) : (
              renderUtrForm(
                `/orders/${currentOrder.id}/pickup-token`,
                isOrderPaid,
                currentOrder.utrReference,
                currentOrder.pickupPin
              )
            )}
          </Card>
        </div>
      </div>

      {isCancelModalOpen && (
        <CancelOrderModal
          isOpen={isCancelModalOpen}
          onClose={() => setIsCancelModalOpen(false)}
          order={currentOrder}
          onSuccess={(updatedOrder) => {
            setOrder(updatedOrder);
          }}
        />
      )}
    </div>
  );
};
