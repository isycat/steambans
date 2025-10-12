/**
 * Calculate the number of full years between two dates.
 * Uses proper date arithmetic instead of approximating with 365.25 days.
 * 
 * @param fromDate - The earlier date
 * @param toDate - The later date (defaults to current date)
 * @returns The number of full years that have passed
 */
export function getYearsBetween(fromDate: Date, toDate: Date = new Date()): number {
    let years = toDate.getFullYear() - fromDate.getFullYear();
    
    // Check if the birthday hasn't occurred yet this year
    const monthDiff = toDate.getMonth() - fromDate.getMonth();
    const dayDiff = toDate.getDate() - fromDate.getDate();
    
    if (monthDiff < 0 || (monthDiff === 0 && dayDiff < 0)) {
        years--;
    }
    
    return years;
}

/**
 * Format a Unix timestamp as a date with age in years.
 * 
 * @param timestamp - Unix timestamp in seconds
 * @returns Formatted string like "Jan 15, 2020 (4 years)"
 */
export function formatDateWithAge(timestamp: number): string {
    const date = new Date(timestamp * 1000);
    const years = getYearsBetween(date);
    const formattedDate = date.toLocaleDateString('en-US', {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
    });
    return `${formattedDate} (${years} years)`;
}
